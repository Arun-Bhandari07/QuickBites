package com.quickbites.delivery;

import com.quickbites.ordering.OrderService;
import com.quickbites.ordering.OrderStatus;
import com.quickbites.shared.*;
import com.quickbites.events.Outbox;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DeliveryService {
    private final JdbcTemplate db;
    private final OrderService orders;
    private final AuditTrail audit;
    private final Outbox outbox;

    DeliveryService(JdbcTemplate db, OrderService orders, AuditTrail audit, Outbox outbox) {
        this.db=db; this.orders=orders; this.audit=audit; this.outbox=outbox;
    }

    void availability(String name, boolean available) {
        db.update("""
            insert into agent(user_id,available) select id,? from _user where user_name=?
            on conflict(user_id) do update set available=excluded.available
            """,available,name);
    }

    Object assignments(String name,long after) {
        return db.queryForList("""
            select d.order_id,d.assigned_at,d.picked_up_at,o.delivery_address,o.latitude,o.longitude,
            o.total_amount,o.payment_method from delivery d join orders o on o.id=d.order_id
            join _user u on d.agent_id=u.id where u.user_name=? and d.order_id>? and d.completed_at is null
            order by d.order_id limit 50
            """,name,after);
    }

    Object track(long id, String name) {
        return db.queryForList("""
            select d.assigned_at,d.picked_up_at,d.completed_at,d.latitude,d.longitude,d.located_at,
            case when d.completed_at is null then d.confirmation end as confirmation
            from delivery d join orders o on o.id=d.order_id join _user u on u.id=o.user_id
            where o.id=? and u.user_name=?
            """,id,name).stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Delivery not found."));
    }

    void location(long id, String name, double latitude, double longitude) {
        ensure(db.update("""
            update delivery set latitude=?,longitude=?,located_at=now() where order_id=? and picked_up_at is not null
            and completed_at is null and agent_id=(select id from _user where user_name=?)
            """,latitude,longitude,id,name));
    }

    @Transactional
    public void requeue(long id) {
        var previous = db.queryForList("delete from delivery where order_id=? and picked_up_at is null returning agent_id", Integer.class,id);
        if (previous.isEmpty()) throw new Conflict("NOT_REASSIGNABLE","Only assigned orders before pickup can be requeued.");
        db.update("update agent set available=false where user_id=?",previous.getFirst());
        audit.record("DISPATCH_RESET", "order:"+id+":agent:"+previous.getFirst());
        outbox.publish("DISPATCH",id);
    }

    @Transactional
    public void pickup(long id, String name) {
        ensure(db.update("""
            update delivery set picked_up_at=now() where order_id=? and picked_up_at is null
            and agent_id=(select id from _user where user_name=?)
            """,id,name));
        orders.transition(id,OrderStatus.OUT_FOR_DELIVERY);
    }

    @Transactional
    public void confirm(long id, String name, UUID code, boolean cashReceived) {
        ensure(db.update("""
            update delivery set completed_at=now(),latitude=null,longitude=null where order_id=? and confirmation=?
            and picked_up_at is not null and completed_at is null and agent_id=(select id from _user where user_name=?)
            """,id,code,name));
        orders.transition(id,OrderStatus.COMPLETED);
        if (cashReceived) {
            if (db.update("update payment set status='PAID',updated_at=now() where order_id=? and status='DUE'", id)==0)
                throw new Conflict("NOT_COD","This order does not require cash.");
            audit.record("CASH_COLLECTED", "order:" + id);
        } else if (!"PAID".equals(db.queryForObject("select status from payment where order_id=?",String.class,id))) {
            throw new Conflict("PAYMENT_DUE","Confirm cash collection first.");
        }
        db.update("update agent set available=true where user_id=(select id from _user where user_name=?)",name);
    }

    private void ensure(int updated) {
        if (updated != 1) throw new ResourceNotFoundException("No matching active delivery.");
    }
}
