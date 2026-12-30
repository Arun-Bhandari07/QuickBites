package com.quickbites.payment;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.PaymentIntentCancelParams;
import com.stripe.param.RefundCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class StripeAdapter implements PaymentProvider {
    private final StripeClient client;
    private final String namespace;

    StripeAdapter(@Value("${quickbites.stripe-key}") String key,
                  @Value("${quickbites.stripe-webhook-secret}") String secret,
                  @Value("${QB_PROVIDER_NAMESPACE:quickbites-v3}") String namespace) {
        if (key.isBlank()!=secret.isBlank()) throw new IllegalArgumentException("Set both Stripe credentials together");
        this.namespace = namespace;
        client = key.isBlank() ? null : StripeClient.builder().setApiKey(key).setConnectTimeout(2000)
                .setReadTimeout(5000).setMaxNetworkRetries(1).build();
    }

    private RequestOptions key(String operation) {
        return RequestOptions.builder().setIdempotencyKey(namespace + ":" + operation).build();
    }

    private Intent view(PaymentIntent value) {
        return new Intent(value.getId(),value.getClientSecret(),value.getAmount(),value.getCurrency(),value.getStatus());
    }

    @Override public Intent create(long order, long minorUnits) {
        var params = PaymentIntentCreateParams.builder().setAmount(minorUnits).setCurrency("npr")
                .addPaymentMethodType("card").putMetadata("order", Long.toString(order)).build();
        try { return view(client.paymentIntents().create(params, key("intent:" + order))); }
        catch (StripeException ex) { throw new IllegalStateException("Could not create intent", ex); }
    }

    @Override public Intent fetch(String id) {
        try { return view(client.paymentIntents().retrieve(id)); }
        catch (StripeException ex) { throw new IllegalStateException("Could not retrieve intent", ex); }
    }

    @Override public void cancel(String id) {
        try { client.paymentIntents().cancel(id, PaymentIntentCancelParams.builder().build(), key("cancel:" + id)); }
        catch (StripeException ex) { throw new IllegalStateException("Could not cancel intent", ex); }
    }

    @Override public Refund refund(String intentId, String refundId) {
        try {
            var refund = refundId == null ? client.refunds().create(RefundCreateParams.builder().setPaymentIntent(intentId).build(),
                    key("refund:" + intentId)) : client.refunds().retrieve(refundId);
            return new Refund(refund.getId(), refund.getStatus());
        } catch (StripeException ex) { throw new IllegalStateException("Refund needs reconciliation", ex); }
    }
}
