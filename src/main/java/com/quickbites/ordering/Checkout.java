package com.quickbites.ordering;

import com.quickbites.cart.CartService;
import com.quickbites.identity.AddressService;
import com.quickbites.identity.Customers;
import com.quickbites.inventory.Inventory;
import com.quickbites.pricing.Pricing;
import com.quickbites.shared.*;
import java.util.Map;
import java.util.List;
import java.util.function.Function;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Checkout {
    record Result(OrderResponseDTO order, boolean replay) {}
    private final Customers customers;
    private final CartService carts;
    private final AddressService addresses;
    private final OrderService orders;
    private final OrderRepository repository;
    private final Inventory stock;
    private final Pricing pricing;
    private final JdbcTemplate db;
    private final Map<PaymentMethod,PaymentPlan> plans;

    Checkout(Customers customers, CartService carts, AddressService addresses, OrderService orders,
             OrderRepository repository, Inventory stock, Pricing pricing, JdbcTemplate db,
             List<PaymentPlan> plans) {
        this.customers = customers;
        this.carts = carts;
        this.addresses = addresses;
        this.orders = orders;
        this.repository = repository;
        this.stock = stock;
        this.pricing = pricing;
        this.db = db;
        this.plans = plans.stream().collect(Collectors.toUnmodifiableMap(PaymentPlan::method,Function.identity()));
    }

    Pricing.Quote quote(String name) { return pricing.quote(carts.getCartWithTotal(name).getTotalPrice()); }

    @Transactional
    public Result place(PlaceOrderRequestDTO req, UUID key, String name, String ifMatch) {
        var customer = customers.lock(name);
        var replay = db.queryForList("select * from checkout_request where user_id=? and request_key=?",customer.getId(),key);
        if (!replay.isEmpty()) {
            var previous = replay.getFirst();
            if (!req.addressId().equals(previous.get("address_id")) || !req.paymentMethod().name().equals(previous.get("method"))
                    || !Objects.equals(req.specialInstructions(), previous.get("instructions"))) {
                throw new Conflict("KEY_REUSED", "Checkout key already used for a different request.");
            }
            return new Result(orders.getOrderByIdForUser((Long) previous.get("order_id"), name), true);
        }
        var terms = plans.get(req.paymentMethod()).begin();
        var address = addresses.get(req.addressId(), name);
        var lines = carts.checkout(name);
        var order = new Order();
        order.setUser(customer);
        order.setDeliveryAddress(address.getFullAddress());
        order.setSpecialInstructions(req.specialInstructions());
        lines.forEach(order::addItem);
        var quote = pricing.quote(order.getTotalAmount());
        if (ifMatch != null && !ifMatch.equals(quote.etag())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.PRECONDITION_FAILED);
        }
        order.place(req.paymentMethod(), terms, quote.deliveryFee(), address.getLatitude(), address.getLongitude());
        repository.saveAndFlush(order);
        stock.reserve(order.getId(), lines.stream().collect(Collectors.toMap(CartService.Line::variantId, CartService.Line::quantity)));
        db.update("insert into checkout_request(user_id,request_key,address_id,instructions,method,order_id) values(?,?,?,?,?,?)",
                customer.getId(), key, req.addressId(), req.specialInstructions(), req.paymentMethod().name(), order.getId());
        db.update("insert into payment(order_id,status,amount) values(?,?,?)", order.getId(),
                terms.paymentState(), order.getTotalAmount());
        orders.record(order);
        return new Result(orders.convertToResponseDTO(order), false);
    }
}
