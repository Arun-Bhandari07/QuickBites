package com.QuickBites.app.enums;

import java.util.Arrays;

public enum RoleName {
    ROLE_ADMIN, ROLE_CUSTOMER, ROLE_RESTAURANT_STAFF;

    public static boolean isBuiltIn(String name) {
        return Arrays.stream(values()).anyMatch(r -> r.name().equals(name));
    }
}
