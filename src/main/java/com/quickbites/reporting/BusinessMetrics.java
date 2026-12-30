package com.quickbites.reporting;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class BusinessMetrics {
    private final JdbcTemplate db;
    private volatile long waiting, overdue, refunds, oldest;
    BusinessMetrics(JdbcTemplate db, MeterRegistry metrics) {
        this.db=db;
        metrics.gauge("quickbites.dispatch.waiting", this, m -> m.waiting);
        metrics.gauge("quickbites.dispatch.oldest.seconds", this, m -> m.oldest);
        metrics.gauge("quickbites.payments.overdue", this, m -> m.overdue);
        metrics.gauge("quickbites.refunds.attention", this, m -> m.refunds);
    }

    @Scheduled(fixedDelayString="PT15S")
    void sample() {
        db.query("""
          select count(*),coalesce(extract(epoch from now()-min(h.occurred_at)),0) from orders o
          join order_history h on h.order_id=o.id and h.status='READY'
          where o.order_status='READY' and not exists (select from delivery d where d.order_id=o.id)
          """, rs -> { waiting=rs.getLong(1); oldest=rs.getLong(2); });
        db.query("""
          select count(*) filter(where status='PENDING' and updated_at<now()-interval '35 minutes'),
                 count(*) filter(where status='REFUND_FAILED' or (status='REFUND_PENDING' and updated_at<now()-interval '15 minutes'))
          from payment where status in ('PENDING','REFUND_FAILED','REFUND_PENDING')
          """,rs -> { overdue=rs.getLong(1); refunds=rs.getLong(2); });
    }
}
