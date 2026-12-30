package com.quickbites.events;

import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class Outbox {
    private final JdbcTemplate db;
    public Outbox(JdbcTemplate db) { this.db = db; }

    @Transactional(propagation=Propagation.MANDATORY)
    public void publish(String kind, long subject) {
        db.update("insert into outbox(kind,subject,trace_id) values (?,?,?)", kind, subject, MDC.get("traceId"));
    }

    public record Message(long id, String kind, long subject, int attempt, String traceId) {}

    public interface Consumer {
        boolean handles(String kind);
        void accept(Message message);
    }
}
