package com.quickbites.inventory;

import com.quickbites.shared.AuditTrail;
import com.quickbites.shared.Conflict;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class Inventory {
    private final JdbcTemplate db;
    private final AuditTrail audit;
    Inventory(JdbcTemplate db, AuditTrail audit) { this.db = db; this.audit = audit; }

    public int available(long variant) {
        return db.queryForObject("select coalesce((select available from inventory where variant_id=?),0)", Integer.class, variant);
    }

    public int adjust(long variant, int delta, UUID reference) {
        db.update("insert into inventory(variant_id) values(?) on conflict do nothing", variant);
        if (move(variant, delta, "ADJUST", reference.toString())) audit.record("INVENTORY_ADJUST", "variant:" + variant);
        return available(variant);
    }

    public void reserve(long order, Map<Long,Integer> quantities) {
        // All transactions acquire inventory rows in the same order.
        new TreeMap<>(quantities).forEach((variant, qty) -> {
            if (available(variant) < qty) throw insufficient();
            move(variant, -qty, "RESERVE", Long.toString(order));
        });
    }

    public void release(long order) {
        String ref = Long.toString(order);
        var rows = db.queryForList("select variant_id,delta from stock_movement where operation='RESERVE' and reference=? order by variant_id", ref);
        for (var row : rows) move((Long) row.get("variant_id"), -(Integer) row.get("delta"), "RELEASE", ref);
    }

    private boolean move(long id, int delta, String operation, String reference) {
        int inserted = db.update("insert into stock_movement(variant_id,delta,operation,reference) values(?,?,?,?) on conflict do nothing",
                id, delta, operation, reference);
        if (inserted == 0) {
            int previous = db.queryForObject("select delta from stock_movement where variant_id=? and operation=? and reference=?",
                    Integer.class, id, operation, reference);
            if (previous != delta) throw new Conflict("KEY_REUSED", "Adjustment key already used for another quantity.");
            return false;
        }
        if (db.update("update inventory set available=available+? where variant_id=? and available+?>=0", delta,id,delta) != 1)
            throw insufficient();
        return true;
    }

    private Conflict insufficient() { return new Conflict("INSUFFICIENT_STOCK", "Not enough items in stock."); }
}
