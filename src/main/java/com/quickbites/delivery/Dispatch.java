package com.quickbites.delivery;

import com.quickbites.events.Outbox;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class Dispatch implements Outbox.Consumer {
    private final JdbcTemplate db;
    private final Outbox outbox;
    Dispatch(JdbcTemplate db, Outbox outbox) { this.db = db; this.outbox = outbox; }

    @Override public boolean handles(String kind) { return kind.equals("DISPATCH"); }

    @Override @Transactional
    public void accept(Outbox.Message event) {
        assign(event.subject());
    }

    private boolean assign(long order) {
        if (db.queryForList("select id from orders where id=? and order_status='READY' for update skip locked", order).isEmpty()
                || !db.queryForList("select order_id from delivery where order_id=?",order).isEmpty()) return true;
        var agents = db.queryForList("""
            select a.user_id from agent a join _user u on u.id=a.user_id
            join user_roles ur on ur.user_id=a.user_id join user_role r on r.id=ur.role_id
            where a.available and r.role='ROLE_DELIVERY_AGENT' and u.verified and not u.suspended
            and not exists(select from delivery d where d.agent_id=a.user_id and completed_at is null)
            order by a.last_assigned nulls first,a.user_id for update of a skip locked limit 1
            """,Integer.class);
        if (agents.isEmpty()) return false;
        db.update("insert into delivery(order_id,agent_id,confirmation) values(?,?,?)",order,agents.getFirst(),UUID.randomUUID());
        db.update("update agent set last_assigned=now(),available=false where user_id=?",agents.getFirst());
        outbox.publish("AGENT_ASSIGNED",order);
        return true;
    }

    // READY itself is a persistent queue when there are no available agents.
    @Scheduled(fixedDelayString="PT10S") @Transactional
    public void waitingOrders() {
        var waiting = db.queryForList("""
                select id from orders o where o.order_status='READY' and not exists
                (select from delivery where order_id=o.id) order by o.id limit 20
                """,Long.class);
        for (var order : waiting) if (!assign(order)) return;
    }
}
