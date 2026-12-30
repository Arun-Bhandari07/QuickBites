package com.quickbites.events;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Relay {
    private final JdbcTemplate db;
    private final List<Outbox.Consumer> consumers;
    private final MeterRegistry metrics;
    private final ObservationRegistry traces;
    private volatile long pending, dead, oldest;

    Relay(JdbcTemplate db, List<Outbox.Consumer> consumers, MeterRegistry metrics, ObservationRegistry traces) {
        this.db = db;
        this.consumers = consumers;
        this.metrics = metrics;
        this.traces = traces;
        metrics.gauge("quickbites.events.pending", this, r -> r.pending);
        metrics.gauge("quickbites.events.dead", this, r -> r.dead);
        metrics.gauge("quickbites.events.oldest.seconds", this, r -> r.oldest);
    }

    @Scheduled(fixedDelayString="PT10S")
    void observeBacklog() {
        db.query("""
            select count(*) filter(where not dead), count(*) filter(where dead),
                   coalesce(extract(epoch from now()-min(created_at) filter(where not dead)),0)
            from outbox where completed_at is null
            """, rs -> { pending = rs.getLong(1); dead = rs.getLong(2); oldest = rs.getLong(3); });
    }

    @Scheduled(fixedDelayString="${quickbites.poll-ms:500}", initialDelayString="${quickbites.poll-ms:500}")
    public void drain() {
        for (int n = 0; n < 32; n++) {
            // Claim one at a time in autocommit. Never hold a DB transaction across provider I/O.
            var claimed = db.query("""
                    update outbox set attempts=attempts+1,available_at=now()+interval '90 seconds'
                    where id=(select id from outbox where completed_at is null and not dead and available_at<=now()
                        order by available_at,id for update skip locked limit 1)
                    returning id,kind,subject,attempts,trace_id
                    """, (rs, row) -> new Outbox.Message(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getInt(4), rs.getString(5)));
            if (claimed.isEmpty()) return;
            var event = claimed.getFirst();
            try {
                Observation.createNotStarted("quickbites.event", traces).lowCardinalityKeyValue("kind", event.kind())
                        .highCardinalityKeyValue("event.id",Long.toString(event.id()))
                        .highCardinalityKeyValue("event.source_trace",event.traceId()==null?"unsampled":event.traceId())
                        .observe(() -> {
                            var handlers = consumers.stream().filter(c -> c.handles(event.kind())).toList();
                            if (handlers.size()!=1) throw new IllegalStateException("Expected one event consumer");
                            handlers.getFirst().accept(event);
                        });
                db.update("update outbox set completed_at=now() where id=? and attempts=?", event.id(), event.attempt());
                metrics.counter("quickbites.events.processed", "kind", event.kind()).increment();
            } catch (RuntimeException ex) {
                int seconds = Math.min(900, 1 << Math.min(event.attempt(), 10));
                seconds += java.util.concurrent.ThreadLocalRandom.current().nextInt(seconds / 2 + 1);
                db.update("update outbox set dead=attempts>=10,available_at=now()+? * interval '1 second' where id=? and attempts=?",
                        seconds, event.id(), event.attempt());
                metrics.counter("quickbites.events.failed", "kind", event.kind()).increment();
                LoggerFactory.getLogger(Relay.class).warn("event={} kind={} attempt={} sourceTrace={} exception={}",
                        event.id(), event.kind(), event.attempt(), event.traceId(), ex.getClass().getSimpleName());
            }
        }
    }
}
