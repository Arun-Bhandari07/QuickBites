package com.quickbites.reporting;

import java.time.LocalDate;
import com.quickbites.shared.BadRequestException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/reports")
class ReportController {
    private final JdbcTemplate db;
    ReportController(JdbcTemplate db) { this.db = db; }

    @GetMapping("/orders")
    public Object report(@RequestParam LocalDate from, @RequestParam LocalDate until) {
        if (!until.isAfter(from) || until.isAfter(from.plusDays(366))) throw new BadRequestException("Use a 1–366 day interval.");
        return db.queryForList("""
            select o.order_status,p.status as payment_status,o.payment_method,count(*) as orders,
              sum(case when o.order_status='COMPLETED' and p.status='PAID' then p.amount else 0 end) as revenue_npr
            from orders o join payment p on p.order_id=o.id
            where o.created_at>=?::date::timestamp at time zone 'Asia/Kathmandu'
              and o.created_at<?::date::timestamp at time zone 'Asia/Kathmandu'
            group by o.order_status,p.status,o.payment_method
            """,from,until);
    }

    @GetMapping("/audit")
    public Object audit(@RequestParam(defaultValue="0") long after) {
        return db.queryForList("select * from audit_entry where id>? order by id limit 100",after);
    }
}
