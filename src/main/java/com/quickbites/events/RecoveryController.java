package com.quickbites.events;

import com.quickbites.shared.AuditTrail;
import com.quickbites.shared.Conflict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController("eventRecoveryController")
@RequestMapping("/api/v1/admin/failed-events")
@PreAuthorize("hasRole('ADMIN')")
class RecoveryController {
    private final JdbcTemplate db;
    private final AuditTrail audit;
    RecoveryController(JdbcTemplate db, AuditTrail audit) { this.db = db; this.audit = audit; }

    @GetMapping
    public Object failed(@RequestParam(defaultValue="0") long after) {
        return db.queryForList("select id,kind,subject,created_at,attempts from outbox where dead and id>? order by id limit 100", after);
    }

    @Transactional @PostMapping("/{id}/retries") @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public void retry(@PathVariable long id) {
        if (db.update("update outbox set attempts=0,dead=false,available_at=now() where id=? and dead",id) == 0)
            throw new Conflict("EVENT_NOT_FAILED", "Only failed events can be retried.");
        audit.record("EVENT_RETRY", "event:" + id);
    }
}
