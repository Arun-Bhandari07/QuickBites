package com.quickbites.payment;

import com.quickbites.events.Outbox;
import com.quickbites.ordering.OrderService;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class PaymentWorker implements Outbox.Consumer {
    private final PaymentProvider provider;
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final OrderService orders;
    private final Outbox outbox;

    PaymentWorker(PaymentProvider provider, JdbcTemplate db, TransactionTemplate tx, OrderService orders, Outbox outbox) {
        this.provider = provider;
        this.db = db;
        this.tx = tx;
        this.orders = orders;
        this.outbox = outbox;
    }

    @Override public boolean handles(String kind) { return kind.equals("PAYMENT_CREATE") || kind.equals("PAYMENT_RECONCILE"); }

    private record Snapshot(String intent, String status, String refund, long minorUnits) {}

    private Snapshot read(long order) {
        return db.queryForObject("select provider_id,status,refund_id,amount from payment where order_id=?",
                (rs,n) -> new Snapshot(rs.getString(1),rs.getString(2),rs.getString(3),
                        rs.getBigDecimal(4).movePointRight(2).longValueExact()), order);
    }

    @Override public void accept(Outbox.Message event) {
        long id = event.subject();
        var snapshot = read(id);
        if (snapshot.intent()==null) {
            if (!snapshot.status().equals("PENDING")) return;
            if (Boolean.TRUE.equals(db.queryForObject("select expires_at<=now() from orders where id=?",Boolean.class,id))) {
                orders.expire(id);
                return;
            }
            var created = provider.create(id, snapshot.minorUnits());
            tx.executeWithoutResult(t -> {
                lockOrder(id);
                db.update("""
                    update payment set provider_id=?,client_secret=case when status='PENDING' then ? else null end,
                    updated_at=now() where order_id=? and provider_id is null
                    """,created.id(),created.secret(),id);
                if (read(id).status().equals("VOID")) outbox.publish("PAYMENT_RECONCILE",id);
            });
            return;
        }
        var intent = provider.fetch(snapshot.intent());
        if (snapshot.minorUnits()!=intent.amount() || !"npr".equals(intent.currency()))
            throw new IllegalStateException("Unexpected provider amount");

        if ("succeeded".equals(intent.status())) {
            boolean refund = Boolean.TRUE.equals(tx.execute(t -> settle(id)));
            if (refund) {
                var result = provider.refund(intent.id(),snapshot.refund());
                String next = switch(result.status()) {
                    case "succeeded" -> "REFUNDED";
                    case "failed", "canceled" -> "REFUND_FAILED";
                    default -> "REFUND_PENDING";
                };
                db.update("update payment set status=?, refund_id=?,updated_at=case when status=? then updated_at else now() end where order_id=? and status='REFUND_PENDING'",
                        next,result.id(),next,id);
            }
        } else if ("VOID".equals(snapshot.status()) && !"canceled".equals(intent.status())) {
            provider.cancel(intent.id());
        }
    }

    private String lockOrder(long id) {
        return db.queryForObject("select order_status from orders where id=? for update", String.class,id);
    }

    private boolean settle(long id) {
        var status = lockOrder(id);
        if (status.equals("AWAITING_PAYMENT")) {
            if (orders.confirmBeforeDeadline(id)) {
                db.update("update payment set status='PAID',client_secret=null,updated_at=now() where order_id=?", id);
                return false;
            }
        } else if (!List.of("CANCELLED", "EXPIRED").contains(status)) return false;
        db.update("update payment set status='REFUND_PENDING',updated_at=now() where order_id=? and status='VOID'",id);
        return read(id).status().equals("REFUND_PENDING");
    }

    @Scheduled(fixedDelayString="PT30S")
    void sweep() {
        for (Long id : db.queryForList("select id from orders where order_status='AWAITING_PAYMENT' and expires_at<=now() order by expires_at limit 100", Long.class)) {
            try { orders.expire(id); }
            catch (org.springframework.dao.TransientDataAccessException busy) {
                org.slf4j.LoggerFactory.getLogger(PaymentWorker.class).warn("Expiry deferred for order {}",id);
            }
        }
        // Recover missing callbacks without repeatedly enqueueing an already failed job.
        db.update("""
            insert into outbox(kind,subject)
            select 'PAYMENT_RECONCILE',p.order_id from payment p
            where p.status in ('PENDING','REFUND_PENDING') and p.updated_at<now()-interval '2 minutes'
            and not exists(select from outbox e where e.subject=p.order_id and e.kind like 'PAYMENT_%'
                and (e.completed_at is null or e.completed_at>now()-interval '2 minutes'))
            order by p.updated_at limit 100
            """);
    }
}
