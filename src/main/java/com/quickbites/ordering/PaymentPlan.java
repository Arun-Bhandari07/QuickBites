package com.quickbites.ordering;

import com.quickbites.shared.Conflict;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

interface PaymentPlan {
    record Terms(OrderStatus initialState, String paymentState, Instant expiresAt) {}
    PaymentMethod method();
    Terms begin();

    @Component
    class Cash implements PaymentPlan {
        public PaymentMethod method() { return PaymentMethod.COD; }
        public Terms begin() { return new Terms(OrderStatus.CONFIRMED, "DUE", null); }
    }

    @Component
    class Card implements PaymentPlan {
        private final Duration window;
        private final boolean enabled;
        Card(@Value("${quickbites.payment-window}") Duration window, @Value("${quickbites.stripe-key}") String key) {
            if (window.isNegative() || window.isZero() || window.compareTo(Duration.ofHours(12))>0)
                throw new IllegalArgumentException("Payment window must be positive and at most twelve hours");
            this.window = window;
            enabled = !key.isBlank();
        }
        public PaymentMethod method() { return PaymentMethod.STRIPE; }
        public Terms begin() {
            if (!enabled) throw new Conflict("PAYMENT_DISABLED", "Online payment is unavailable.");
            return new Terms(OrderStatus.AWAITING_PAYMENT,"PENDING", Instant.now().plus(window));
        }
    }
}
