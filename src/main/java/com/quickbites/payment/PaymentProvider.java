package com.quickbites.payment;

public interface PaymentProvider {
    record Intent(String id, String secret, long amount, String currency, String status) {}
    record Refund(String id, String status) {}
    Intent create(long order, long minorUnits);
    Intent fetch(String id);
    void cancel(String id);
    Refund refund(String intentId, String refundId);
}
