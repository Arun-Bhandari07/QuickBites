package com.quickbites;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ArchitectureTest {
    @Test void modulesRemainAcyclic() {
        ApplicationModules.of(QuickBitesApplication.class).verify();
    }
}
