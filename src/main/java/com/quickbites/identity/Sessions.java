package com.quickbites.identity;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.quickbites.shared.AuditTrail;

@Service
public class Sessions {
    record Grant(UUID id, String refreshToken, String username) {}
    private final JdbcTemplate db;
    private final AuditTrail audit;

    Sessions(JdbcTemplate db, AuditTrail audit) { this.db = db; this.audit = audit; }

    Grant start(User user) {
        UUID id = UUID.randomUUID();
        db.update("insert into login_session(id,user_id,expires_at) values (?,?,now()+interval '7 days')", id, user.getId());
        audit.record("SESSION_CREATED", "user:" + user.getId());
        return grant(id, user.getUserName());
    }

    private Grant grant(UUID id, String username) {
        var token = Credentials.create();
        db.update("insert into refresh_grant(session_id,digest) values (?,?)", id, Credentials.digest(token));
        return new Grant(id, token, username);
    }

    // Commit family revocation before the caller returns a 401 for a reused grant.
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public Grant rotate(String raw) {
        var digest = Credentials.digest(raw);
        var row = db.queryForList("""
                select s.id,u.user_name,g.consumed_at from refresh_grant g join login_session s on s.id=g.session_id
                join _user u on u.id=s.user_id where g.digest=? and s.revoked_at is null and s.expires_at>now()
                and not u.suspended and u.verified for update of s,g
                """, digest);
        if (row.isEmpty()) throw new BadCredentialsException("Invalid grant");
        var id = (UUID) row.getFirst().get("id");
        if (row.getFirst().get("consumed_at") != null) {
            revoke(id);
            audit.record("REFRESH_REUSE", "session:" + id);
            throw new BadCredentialsException("Invalid grant");
        }
        db.update("update refresh_grant set consumed_at=now() where digest=?", digest);
        return grant(id, (String) row.getFirst().get("user_name"));
    }

    boolean active(String id, int userId) {
        return Boolean.TRUE.equals(db.queryForObject("""
                select exists(select from login_session where id=cast(? as uuid) and user_id=?
                and expires_at>now() and revoked_at is null)
                """, Boolean.class, id, userId));
    }

    @Transactional
    public void revoke(UUID id) {
        db.update("update login_session set revoked_at=now() where id=?", id);
        audit.record("SESSION_REVOKED", "session:" + id);
    }

    @Transactional
    public void revokeAll(int userId) {
        db.update("update login_session set revoked_at=now() where user_id=? and revoked_at is null", userId);
        audit.record("SESSIONS_REVOKED", "user:" + userId);
    }

    @Scheduled(fixedDelayString="PT1H")
    void cleanup() {
        db.update("delete from login_session where expires_at<now()");
        db.update("delete from account_challenge where expires_at<now()");
    }
}
