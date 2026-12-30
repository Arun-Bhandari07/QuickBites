package com.quickbites.identity;


import java.util.Arrays;

public enum RoleName {
    ROLE_ADMIN, ROLE_CUSTOMER, ROLE_RESTAURANT_STAFF, ROLE_DELIVERY_AGENT;

    public static boolean isBuiltIn(String name) {
        return Arrays.stream(values()).anyMatch(r -> r.name().equals(name));
    }
}
