package com.quickbites.ordering;

public enum OrderStatus {
    AWAITING_PAYMENT, CONFIRMED, PREPARING, READY, OUT_FOR_DELIVERY, COMPLETED, CANCELLED, EXPIRED;

    boolean allows(OrderStatus next) {
        return switch (this) {
            case AWAITING_PAYMENT -> next == CONFIRMED || next == EXPIRED || next == CANCELLED;
            case CONFIRMED -> next == PREPARING || next == CANCELLED;
            case PREPARING -> next == READY;
            case READY -> next == OUT_FOR_DELIVERY;
            case OUT_FOR_DELIVERY -> next == COMPLETED;
            case EXPIRED, CANCELLED, COMPLETED -> false;
        };
    }
}
