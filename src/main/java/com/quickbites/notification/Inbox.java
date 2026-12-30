package com.quickbites.notification;

import com.quickbites.events.Outbox;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
class Inbox implements Outbox.Consumer {
    private final JdbcTemplate db;
    private final Updates updates;
    Inbox(JdbcTemplate db, Updates updates) { this.db = db; this.updates = updates; }

    @GetMapping("/api/v1/notifications")
    public Object list(Principal user, @RequestParam(defaultValue="0") long after) {
        return db.queryForList("""
            select n.id,n.kind,n.order_id,n.created_at from notification n join _user u on u.id=n.user_id
            where n.id>? and u.user_name=? order by n.id limit 100
            """,after,user.getName());
    }

    @Override public boolean handles(String kind) { return kind.startsWith("ORDER_") || kind.equals("AGENT_ASSIGNED"); }
    @Override public void accept(Outbox.Message event) {
        String target = event.kind().equals("AGENT_ASSIGNED") ? "select agent_id from delivery where order_id=?"
                : "select user_id from orders where id=?";
        var recipients = db.queryForList(target,Integer.class,event.subject());
        if (recipients.isEmpty()) return; // assignment may already have been recalled
        Integer id = recipients.getFirst();
        db.update("insert into notification(event_id,user_id,kind,order_id) values (?,?,?,?) on conflict do nothing",
                event.id(),id,event.kind(),event.subject());
        updates.notify(db.queryForObject("select user_name from _user where id=?",String.class,id));
    }
}
