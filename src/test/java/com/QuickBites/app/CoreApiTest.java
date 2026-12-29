package com.QuickBites.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.config.name=quickbites-core",
        "spring.datasource.url=${CORE_TEST_DB_URL:jdbc:h2:mem:quickbites;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
        "spring.datasource.username=${CORE_TEST_DB_USER:sa}", "spring.datasource.password=${CORE_TEST_DB_PASSWORD:}",
        "core.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "core.admin-password=only-for-tests"
})
@AutoConfigureMockMvc
class CoreApiTest {
    private static final String ADMIN = "/api/v1/admin/";
    private static final String SIGNUP = "/api/v1/auth/signup/customer";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String CART = "/api/v1/cart";
    private static final String ORDERS = "/api/v1/orders";
    private static final String ADDRESSES = "/api/v1/user/addresses";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    private JsonNode send(MockHttpServletRequestBuilder request, String token, String body, int expected) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        var result = mvc.perform(request).andExpect(status().is(expected));
        if (expected >= 400) {
            result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(expected)).andExpect(jsonPath("$.code").isString())
                    .andExpect(jsonPath("$.instance").isString()).andExpect(jsonPath("$.trace").doesNotExist());
        }
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode signup(String name) throws Exception {
        String body = """
                {"userName":"%s","email":"%s@example.org","firstName":"Test","lastName":"User","password":"only-for-tests"}
                """.formatted(name, name);
        JsonNode user = send(post(SIGNUP), null, body, 201);
        assertThat(user.has("password")).isFalse();
        assertThat(user.at("/roles/0").asText()).isEqualTo("ROLE_CUSTOMER");
        return user;
    }

    private String login(String name) throws Exception {
        return send(post(LOGIN), null, "{\"username\":\"" + name + "\",\"password\":\"only-for-tests\"}", 200)
                .get("accessToken").asText();
    }

    @Test
    void securityAndMvcShareProblemDetails() throws Exception {
        send(get(CART), null, null, 401);
        send(get(CART), "invalid", null, 401);
        send(post(LOGIN), null, "{\"username\":\"admin\",\"password\":\"incorrect\"}", 401);
        send(post(SIGNUP), null, "{bad json", 400);
        var error = send(post(SIGNUP), null, "{\"password\":\"hidden\"}", 400);
        assertThat(error.get("errors").size()).isGreaterThan(1);
        assertThat(error.toString()).doesNotContain("hidden");
        send(get("/public/food-items/invalid"), null, null, 400);
        send(get("/public/food-items?size=101"), null, null, 400);
        send(get("/public/pending-agents"), null, null, 404);
        send(get("/v3/api-docs"), null, null, 200);
    }

    @Test
    void permissionCrudProtectsBuiltInsAndRejectsInvalidAssignments() throws Exception {
        String admin = login("admin");
        String path = ADMIN + "permissions";
        int id = send(post(path), admin, "{\"name\":\"MENU_EXPORT\"}", 201).get("id").asInt();
        send(put(path + "/" + id), admin, "{\"name\":\"MENU_EXPORT\",\"description\":\"Export a menu\"}", 200);
        assertThat(send(get(path + "/" + id), admin, null, 200).get("description").asText()).isEqualTo("Export a menu");
        send(delete(path + "/" + id), admin, null, 204);
        send(get(path + "/" + id), admin, null, 404);
        send(post(ADMIN + "roles"), admin, "{\"name\":\"ROLE_EXPORT\",\"permissionIds\":[" + id + "]}", 404);
        int builtIn = db.queryForObject("select id from permission where name='ORDER_CREATE'", Integer.class);
        send(delete(path + "/" + builtIn), admin, null, 400);
    }

    @Test
    void staffCanAdvanceButNotReopenOrders() throws Exception {
        String admin = login("admin");
        int employee = signup("employee").get("id").asInt();
        int role = db.queryForObject("select id from user_role where role='ROLE_RESTAURANT_STAFF'", Integer.class);
        send(put(ADMIN + "users/" + employee + "/roles"), admin, "{\"roleIds\":[" + role + "]}", 200);
        String staff = login("employee");
        signup("guest1");
        String customer = login("guest1");
        long category = send(post(ADMIN + "food-categories"), admin,
                "{\"name\":\"Drinks\",\"active\":true}", 201).get("id").asLong();
        long food = send(post(ADMIN + "food-items"), admin,
                "{\"name\":\"Tea\",\"price\":20,\"active\":true,\"categoryId\":" + category + "}", 201).get("id").asLong();
        long variant = send(post(ADMIN + "food-variants"), admin,
                "{\"name\":\"Cup\",\"price\":20,\"foodItemId\":" + food + "}", 201).get("id").asLong();
        send(post(CART + "/items"), customer,
                "{\"foodItemId\":" + food + ",\"foodVariantId\":" + variant + ",\"quantity\":1}", 201);
        long address = send(post(ADDRESSES), customer, "{\"title\":\"Home\",\"fullAddress\":\"Butwal\"}", 201).get("id").asLong();
        var order = send(post(ORDERS), customer, "{\"addressId\":" + address + "}", 201);
        String path = "/api/v1/staff/orders/" + order.get("orderId").asLong() + "/status";
        send(patch(path), customer, "{\"status\":\"PREPARING\"}", 403);
        send(patch(path), staff, "{\"status\":\"COMPLETED\"}", 400);
        for (String status : new String[]{"PREPARING", "READY", "COMPLETED"}) {
            send(patch(path), staff, "{\"status\":\"" + status + "\"}", 200);
        }
        send(patch(path), staff, "{\"status\":\"READY\"}", 400);
        send(get("/api/v1/staff/orders"), staff, null, 200);
        send(get(CART), staff, null, 403);
    }

    @Test
    void databaseGrantsChangeWithoutReissuingTokensAndDeletedUsersLoseAccess() throws Exception {
        var user = signup("editor");
        String editor = login("editor");
        String admin = login("admin");
        String path = ADMIN + "users/" + user.get("id").asInt();
        send(get(ADMIN + "roles"), editor, null, 403);
        send(get(ADMIN + "users"), editor, null, 403);
        send(put(path + "/roles"), editor, "{\"roleIds\":[1]}", 403);
        send(post(ADMIN + "permissions"), admin, "{\"name\":\"ROLE_ADMIN\"}", 400);
        int permission = db.queryForObject("select id from permission where name='USER_READ'", Integer.class);
        int role = send(post(ADMIN + "roles"), admin,
                "{\"name\":\"ROLE_EDITOR\",\"permissionIds\":[" + permission + "]}", 201).get("id").asInt();
        send(put(path + "/roles"), admin, "{\"roleIds\":[" + role + "]}", 200);
        send(get(ADMIN + "users"), editor, null, 200);
        send(put(ADMIN + "roles/" + role), admin, "{\"name\":\"ROLE_EDITOR\",\"permissionIds\":[]}", 200);
        send(get(ADMIN + "users"), editor, null, 403);
        send(delete(path), admin, null, 204);
        send(get("/api/v1/users/me"), editor, null, 401);
        send(delete(ADMIN + "roles/" + role), admin, null, 204);
    }

    @Test
    void checkoutUsesOwnedAddressVariantPriceAndImmutableOrderLines() throws Exception {
        String admin = login("admin");
        signup("buyer");
        signup("other");
        String buyer = login("buyer");
        String other = login("other");
        String category = "{\"name\":\"Pizza\",\"active\":true}";
        send(post(ADMIN + "food-categories"), buyer, category, 403);
        long cid = send(post(ADMIN + "food-categories"), admin, category, 201).get("id").asLong();
        send(post(ADMIN + "food-categories"), admin, category, 409);
        long food = send(post(ADMIN + "food-items"), admin,
                "{\"name\":\"Veg\",\"price\":100,\"active\":true,\"categoryId\":" + cid + "}", 201).get("id").asLong();
        String variant = "{\"name\":\"Large\",\"price\":150,\"foodItemId\":" + food + "}";
        long vid = send(post(ADMIN + "food-variants"), admin, variant, 201).get("id").asLong();
        String line = "{\"foodItemId\":" + food + ",\"foodVariantId\":" + vid + ",\"quantity\":2}";
        long lineId = send(post(CART + "/items"), buyer, line, 201).get("id").asLong();
        send(delete(CART + "/items/" + lineId), other, null, 404);
        assertThat(send(get(CART), buyer, null, 200).get("totalPrice").asDouble()).isEqualTo(300);
        long address = send(post(ADDRESSES), buyer, "{\"title\":\"Home\",\"fullAddress\":\"Butwal\"}", 201).get("id").asLong();
        send(put(ADDRESSES + "/" + address), buyer, "{\"title\":\"New\",\"fullAddress\":\"New address\"}", 200);
        assertThat(db.queryForObject("select updated_by from address where id=?", String.class, address)).isEqualTo("user:buyer");
        String checkout = "{\"addressId\":" + address + "}";
        send(post(ORDERS), other, checkout, 404);
        var order = send(post(ORDERS), buyer, checkout, 201);
        String path = ORDERS + "/" + order.get("orderId").asLong();
        assertThat(order.get("totalAmount").asDouble()).isEqualTo(300);
        assertThat(send(get(CART), buyer, null, 200).get("items").size()).isZero();
        send(post(ORDERS), buyer, checkout, 400);
        send(get(path), other, null, 404);
        send(post(path + "/cancellations"), other, null, 404);
        send(delete(ADMIN + "food-variants/" + vid), admin, null, 204);
        assertThat(send(get(path), buyer, null, 200).at("/items/0/variantName").asText()).isEqualTo("Large");
        send(post(path + "/cancellations"), buyer, null, 200);
        send(post(path + "/cancellations"), buyer, null, 400);
    }
}
