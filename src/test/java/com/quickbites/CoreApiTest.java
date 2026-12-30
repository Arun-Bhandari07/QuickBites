package com.quickbites;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.*;
import com.quickbites.events.Relay;
import com.quickbites.payment.PaymentProvider;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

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
        "spring.config.name=quickbites-production", "quickbites.poll-ms=3600000", "springdoc.api-docs.enabled=true",
        "quickbites.limits.login=500", "quickbites.limits.signup=500", "quickbites.limits.checkout=100",
        "quickbites.limits.write=500", "quickbites.email-enabled=false", "management.tracing.enabled=false",
        "quickbites.stripe-key=test-adapter", "quickbites.stripe-webhook-secret=test-signature",
        "quickbites.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "quickbites.admin-password=only-for-tests"
})
@AutoConfigureMockMvc
class CoreApiTest {
    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        var postgres = new PostgreSQLContainer<>(DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres"));
        var redis = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);
        postgres.start();
        redis.start();
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.url", () -> "redis://" + redis.getHost() + ":" + redis.getFirstMappedPort());
    }

    private MockHttpServletRequestBuilder create(String path) { return post(path).header("Idempotency-Key", UUID.randomUUID()); }
    private static final String ADMIN = "/api/v1/admin/";
    private static final String SIGNUP = "/api/v1/auth/registrations";
    private static final String LOGIN = "/api/v1/auth/sessions";
    private static final String CART = "/api/v1/cart";
    private static final String ORDERS = "/api/v1/orders";
    private static final String ADDRESSES = "/api/v1/customers/me/addresses";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired Relay relay;
    @MockitoBean PaymentProvider provider;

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
        send(get("/api/v1/catalog/food-items/invalid"), null, null, 400);
        send(get("/api/v1/catalog/food-items?size=101"), null, null, 400);
        send(get("/api/v1/catalog/pending-agents"), null, null, 404);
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
    void kitchenDispatchAndCashCollectionAreAtomic() throws Exception {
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
        send(create("/api/v1/inventory/" + variant + "/adjustments"), admin, "{\"delta\":1}", 200);
        var order = send(create(ORDERS), customer, "{\"paymentMethod\":\"COD\",\"addressId\":" + address + "}", 201);
        String path = "/api/v1/staff/orders/" + order.get("orderId").asLong() + "/status";
        send(patch(path), customer, "{\"status\":\"PREPARING\"}", 403);
        send(patch(path), staff, "{\"status\":\"COMPLETED\"}", 400);
        for (String status : new String[]{"PREPARING", "READY"}) {
            send(patch(path), staff, "{\"status\":\"" + status + "\"}", 200);
        }
        send(patch(path), staff, "{\"status\":\"READY\"}", 409);
        send(get("/api/v1/staff/orders"), staff, null, 200);
        send(get(CART), staff, null, 403);
        int courierId = signup("courier").get("id").asInt();
        int agentRole = db.queryForObject("select id from user_role where role='ROLE_DELIVERY_AGENT'", Integer.class);
        send(put(ADMIN + "users/" + courierId + "/roles"),admin,"{\"roleIds\":["+agentRole+"]}",200);
        String courier = login("courier");
        send(put("/api/v1/delivery-agents/me/availability"),courier,"{\"available\":true}",204);
        relay.drain();
        long id = order.get("orderId").asLong();
        String delivery = "/api/v1/deliveries/" + id;
        send(post(delivery+"/pickups"),courier,null,204);
        var code = send(get(ORDERS+"/"+id+"/delivery"),customer,null,200).get("confirmation");
        send(post(delivery+"/confirmations"),courier,"{\"code\":"+code+"}",409);
        send(post(delivery+"/confirmations"),courier,"{\"code\":"+code+",\"cashReceived\":true}",204);
        assertThat(send(get(ORDERS+"/"+id),customer,null,200).get("orderStatus").asText()).isEqualTo("COMPLETED");
        assertThat(send(get(ORDERS+"/"+id+"/payment"),customer,null,200).get("status").asText()).isEqualTo("PAID");
        relay.drain();
        assertThat(send(get("/api/v1/notifications"),customer,null,200).size()).isEqualTo(5);
    }

    @Test
    void reuseRevokesRotatedFamilyButOtherSessionsSurvive() throws Exception {
        signup("sessions");
        String otherSession = login("sessions");
        var login = send(post(LOGIN),null,"{\"username\":\"sessions\",\"password\":\"only-for-tests\"}",200);
        String request = "{\"refreshToken\":"+login.get("refreshToken")+"}";
        var rotated = send(post(LOGIN+"/refresh"),null,request,200);
        var access = rotated.get("accessToken").asText();
        send(get(CART),access,null,200);
        send(post(LOGIN+"/refresh"),null,request,401);
        send(get(CART),access,null,401);
        send(delete(LOGIN+"/current"),otherSession,null,204);
        send(get(CART),otherSession,null,401);
    }

    private record Item(long food, long variant) {}
    private record Buyer(String token, String checkout) {}

    private Item menu(String name) throws Exception {
        String admin = login("admin");
        long category = send(post(ADMIN + "food-categories"), admin,
                "{\"name\":\""+name+"\",\"active\":true}", 201).get("id").asLong();
        long food = send(post(ADMIN + "food-items"), admin,
                "{\"name\":\"Soup\",\"price\":100,\"active\":true,\"categoryId\":" + category + "}", 201).get("id").asLong();
        long variant = send(post(ADMIN + "food-variants"), admin,
                "{\"name\":\"Cup\",\"price\":100,\"foodItemId\":" + food + "}", 201).get("id").asLong();
        send(create("/api/v1/inventory/" + variant + "/adjustments"), admin, "{\"delta\":1}", 200);
        return new Item(food,variant);
    }

    private Buyer prepare(String name, Item item, String method) throws Exception {
        signup(name);
        String token = login(name);
        send(post(CART + "/items"), token,
                "{\"foodItemId\":" + item.food + ",\"foodVariantId\":" + item.variant + ",\"quantity\":1}", 201);
        long address = send(post(ADDRESSES),token,"{\"title\":\"Home\",\"fullAddress\":\"Butwal\"}",201).get("id").asLong();
        return new Buyer(token,"{\"addressId\":"+address+",\"paymentMethod\":\""+method+"\"}");
    }

    @Test
    void twoBuyersCompeteForLastItemAndLoserKeepsCart() throws Exception {
        var item = menu("Last item");
        var users = List.of(prepare("racerA",item,"COD"),prepare("racerB",item,"COD"));
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var tasks = users.stream().map(b -> pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return mvc.perform(create(ORDERS).header("Authorization","Bearer "+b.token)
                        .contentType(MediaType.APPLICATION_JSON).content(b.checkout)).andReturn().getResponse().getStatus();
            })).toList();
            var results = List.of(tasks.get(0).get(10,TimeUnit.SECONDS),tasks.get(1).get(10,TimeUnit.SECONDS));
            assertThat(results).containsExactlyInAnyOrder(201,409);
            assertThat(send(get(CART),users.get(results.indexOf(409)).token,null,200).get("items").size()).isOne();
        }
        assertThat(db.queryForObject("select available from inventory where variant_id=?",Integer.class,item.variant)).isZero();
    }

    @Test
    void providerTimeoutRetriesAndLatePaymentTriggersOneRefundWithNoFulfilment() throws Exception {
        var item = menu("Card payment");
        var buyer = prepare("late",item,"STRIPE");
        long id = send(create(ORDERS),buyer.token,buyer.checkout,201).get("orderId").asLong();
        when(provider.create(id,12000)).thenThrow(new IllegalStateException("timeout"))
                .thenReturn(new PaymentProvider.Intent("pi_late","client",12000,"npr","requires_payment_method"));
        relay.drain();
        assertThat(db.update("update outbox set available_at=now() where subject=? and kind='PAYMENT_CREATE' and attempts=1 and completed_at is null",id)).isOne();
        relay.drain();
        verify(provider,times(2)).create(id,12000);
        db.update("update orders set expires_at=now()-interval '1 minute' where id=?",id);
        when(provider.fetch("pi_late")).thenReturn(new PaymentProvider.Intent("pi_late",null,12000,"npr","succeeded"));
        when(provider.refund("pi_late",null)).thenReturn(new PaymentProvider.Refund("re_late","succeeded"));
        db.update("insert into outbox(kind,subject) values('PAYMENT_RECONCILE',?)",id);
        relay.drain();
        relay.drain();
        verify(provider,times(1)).refund("pi_late",null);
        assertThat(db.queryForObject("select order_status from orders where id=?",String.class,id)).isEqualTo("EXPIRED");
        assertThat(db.queryForObject("select status from payment where order_id=?",String.class,id)).isEqualTo("REFUNDED");
        assertThat(db.queryForObject("select available from inventory where variant_id=?",Integer.class,item.variant)).isOne();
    }

    @Test
    void repeatedRecoveryRequestsAreThrottledWithRetryGuidance() throws Exception {
        String path = "/api/v1/auth/password-reset-requests";
        String body = "{\"email\":\"nobody@example.org\"}";
        for (int i=0; i<3; i++) send(post(path), null, body, 409);
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void simultaneousRetriesProduceOneOrderAndOneStockMovement() throws Exception {
        var item = menu("Duplicate click");
        var buyer = prepare("duplicate",item,"COD");
        var key = UUID.randomUUID();
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> task = () -> {
                barrier.await(5,TimeUnit.SECONDS);
                return mvc.perform(post(ORDERS).header("Idempotency-Key",key).header("Authorization","Bearer "+buyer.token)
                        .contentType(MediaType.APPLICATION_JSON).content(buyer.checkout)).andReturn().getResponse().getStatus();
            };
            var first = pool.submit(task);
            var second = pool.submit(task);
            assertThat(List.of(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,201);
        }
        assertThat(db.queryForObject("select count(*) from stock_movement where operation='RESERVE' and variant_id=?",Integer.class,item.variant)).isOne();
    }

    @Test
    void signedWebhookIsDeduplicatedAndPaymentIsReconciledBeforeKitchenRelease() throws Exception {
        var buyer = prepare("cardholder",menu("Card meal"),"STRIPE");
        long id = send(create(ORDERS),buyer.token,buyer.checkout,201).get("orderId").asLong();
        when(provider.create(id,12000)).thenReturn(new PaymentProvider.Intent("pi_test","secret",12000,"npr","requires_payment_method"));
        relay.drain();
        String path = "/api/v1/webhooks/stripe";
        String payload = """
                {"id":"evt_payment","api_version":"%s","object":"event","type":"payment_intent.succeeded",
                 "data":{"object":{"object":"payment_intent","id":"pi_test"}}}
                """.formatted(com.stripe.Stripe.API_VERSION);
        long epoch = java.time.Instant.now().getEpochSecond();
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec("test-signature".getBytes(java.nio.charset.StandardCharsets.UTF_8),"HmacSHA256"));
        var signature = "t="+epoch+",v1="+java.util.HexFormat.of().formatHex(mac.doFinal((epoch+"."+payload).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        send(post(path).header("Stripe-Signature",signature),null,payload+" ",400);
        for (int i=0;i<2;i++) send(post(path).header("Stripe-Signature",signature),null,payload,204);
        assertThat(db.queryForObject("select count(*) from outbox where subject=? and kind='PAYMENT_RECONCILE'",Integer.class,id)).isOne();
        assertThat(send(get(ORDERS+"/"+id),buyer.token,null,200).get("orderStatus").asText()).isEqualTo("AWAITING_PAYMENT");
        when(provider.fetch("pi_test")).thenReturn(new PaymentProvider.Intent("pi_test",null,12000,"npr","succeeded"));
        relay.drain();
        assertThat(send(get(ORDERS+"/"+id),buyer.token,null,200).get("orderStatus").asText()).isEqualTo("CONFIRMED");
    }

    @Test
    void failedEventIsQuarantinedAndAuditedReplayIsPossible() throws Exception {
        Long job = db.queryForObject("insert into outbox(kind,subject,attempts) values ('UNSUPPORTED',1,9) returning id",Long.class);
        relay.drain();
        assertThat(db.queryForObject("select dead from outbox where id=?",Boolean.class,job)).isTrue();
        send(post(ADMIN+"failed-events/"+job+"/retries"),login("admin"),null,202);
        assertThat(db.queryForObject("select count(*) from audit_entry where subject=?",Integer.class,"event:"+job)).isOne();
        db.update("delete from outbox where id=?",job);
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
        String checkout = "{\"paymentMethod\":\"COD\",\"addressId\":" + address + "}";
        send(create(ORDERS), other, checkout, 404);
        send(create(ORDERS), buyer, checkout, 409);
        send(create("/api/v1/inventory/" + vid + "/adjustments"), admin, "{\"delta\":2}", 200);
        send(create(ORDERS).header("If-Match","\"stale\""),buyer,checkout,412);
        var quote = mvc.perform(post(ORDERS+"/quotes").header("Authorization","Bearer "+buyer))
                .andExpect(status().isOk()).andExpect(header().exists("ETag")).andReturn().getResponse().getHeader("ETag");
        UUID key = UUID.randomUUID();
        var order = send(post(ORDERS).header("Idempotency-Key",key).header("If-Match",quote), buyer, checkout, 201);
        var replay = send(post(ORDERS).header("Idempotency-Key",key), buyer, checkout, 200);
        assertThat(replay.get("orderId")).isEqualTo(order.get("orderId"));
        send(post(ORDERS).header("Idempotency-Key",key), buyer, checkout.replace("COD","STRIPE"), 409);
        String path = ORDERS + "/" + order.get("orderId").asLong();
        assertThat(order.get("totalAmount").asDouble()).isEqualTo(320);
        assertThat(send(get(CART), buyer, null, 200).get("items").size()).isZero();
        send(create(ORDERS), buyer, checkout, 400);
        send(get(path), other, null, 404);
        send(post(path + "/cancellations"), other, null, 404);
        send(delete(ADMIN + "food-variants/" + vid), admin, null, 409);
        assertThat(send(get(path), buyer, null, 200).at("/items/0/variantName").asText()).isEqualTo("Large");
        send(post(path + "/cancellations"), buyer, null, 200);
        send(post(path + "/cancellations"), buyer, null, 409);
        assertThat(db.queryForObject("select available from inventory where variant_id=?",Integer.class,vid)).isEqualTo(2);
    }
}
