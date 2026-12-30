package com.quickbites.shared;

import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditTrail {
    private final JdbcTemplate db;
    private final AuditorAware<String> actor;

    public AuditTrail(JdbcTemplate db, AuditorAware<String> actor) {
        this.db = db;
        this.actor = actor;
    }

    public void record(String action, String subject) {
        db.update("insert into audit_entry(actor,action,subject) values (?,?,?)",
                actor.getCurrentAuditor().orElse("system"), action, subject);
    }
}
