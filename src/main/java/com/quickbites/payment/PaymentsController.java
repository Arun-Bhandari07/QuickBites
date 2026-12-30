package com.quickbites.payment;

import com.quickbites.events.Outbox;
import com.quickbites.shared.BadRequestException;
import com.quickbites.shared.ResourceNotFoundException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class PaymentsController {
    private final JdbcTemplate db;
    private final Outbox outbox;
    private final String secret;
    PaymentsController(JdbcTemplate db, Outbox outbox, @Value("${quickbites.stripe-webhook-secret}") String secret) {
        this.db=db;
        this.outbox=outbox;
        this.secret=secret;
    }

    @GetMapping("/orders/{id}/payment")
    public Object payment(@PathVariable long id, Principal user) {
        return db.queryForList("""
            select p.amount,p.status,p.client_secret as "clientSecret" from payment p
            join orders o on o.id=p.order_id join _user u on u.id=o.user_id where o.id=? and u.user_name=?
            """,id,user.getName()).stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Payment not found."));
    }

    @Transactional
    @PostMapping("/webhooks/stripe") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void webhook(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signature) {
        if (secret.isBlank()) throw new ResourceNotFoundException("Payment provider disabled.");
        try {
            var event = Webhook.constructEvent(payload,signature,secret);
            if (!event.getType().startsWith("payment_intent.")) return;
            if (db.update("insert into provider_receipt(event_id) values(?) on conflict do nothing",event.getId())==0) return;
            String intent = event.getDataObjectDeserializer().getObject()
                    .filter(com.stripe.model.PaymentIntent.class::isInstance)
                    .map(com.stripe.model.PaymentIntent.class::cast).map(com.stripe.model.PaymentIntent::getId)
                    .orElseThrow(() -> new BadRequestException("Unsupported provider event version."));
            // Read Stripe's authoritative state asynchronously, never trust delivery ordering.
            db.queryForList("select order_id from payment where provider_id=?",Long.class,intent)
                    .forEach(id -> outbox.publish("PAYMENT_RECONCILE",id));
        } catch (SignatureVerificationException | IllegalArgumentException ex) {
            throw new BadRequestException("Invalid provider event.");
        }
    }
}
