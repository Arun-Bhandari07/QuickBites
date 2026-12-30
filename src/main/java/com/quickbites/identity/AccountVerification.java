package com.quickbites.identity;

import com.quickbites.events.Outbox;
import com.quickbites.shared.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountVerification implements Outbox.Consumer {
    private final JdbcTemplate db;
    private final Outbox events;
    private final JavaMailSender mail;
    private final Sessions sessions;
    private final PasswordEncoder encoder;
    private final String sender;
    private final boolean enabled;

    AccountVerification(JdbcTemplate db, Outbox events, JavaMailSender mail, Sessions sessions, PasswordEncoder encoder,
                        @Value("${quickbites.sender}") String sender, @Value("${quickbites.email-enabled}") boolean enabled) {
        this.db=db; this.events=events; this.mail=mail; this.sessions=sessions; this.encoder=encoder;
        this.sender=sender; this.enabled=enabled;
    }

    void registration(User user) {
        if (enabled) {
            user.setVerified(false);
            events.publish("VERIFY",user.getId());
        }
    }

    @Transactional
    public void request(String email) {
        if (!enabled) throw new Conflict("EMAIL_DISABLED","Account email is unavailable.");
        db.query("select id,verified from _user where email=? and not suspended and user_name<>'admin'",
                rs -> { events.publish(rs.getBoolean(2) ? "RESET" : "VERIFY",rs.getInt(1)); }, email.toLowerCase(Locale.ROOT));
    }

    @Override public boolean handles(String kind) { return kind.equals("VERIFY") || kind.equals("RESET"); }
    @Override public void accept(Outbox.Message message) {
        if (!enabled) throw new IllegalStateException("Mail unavailable");
        var recipients = db.queryForList("select email from _user where id=? and verified=? and not suspended",
                String.class,message.subject(),message.kind().equals("RESET"));
        if (recipients.isEmpty()) return;
        if (Boolean.TRUE.equals(db.queryForObject("select exists(select from outbox where subject=? and kind=? and id>?)",
                Boolean.class,message.subject(),message.kind(),message.id()))) return;
        String token = Credentials.create();
        db.update("""
           insert into account_challenge(user_id,purpose,digest,expires_at) values (?,?,?,now()+interval '15 minutes')
           on conflict(user_id,purpose) do update set digest=excluded.digest,expires_at=excluded.expires_at
           """,message.subject(),message.kind(),Credentials.digest(token));
        var email = new SimpleMailMessage();
        email.setFrom(sender);
        email.setTo(recipients.getFirst());
        email.setSubject("QuickBites " + message.kind());
        email.setText("Use this single-use code within 15 minutes: " + token);
        mail.send(email);
    }

    @Transactional
    public void confirm(String token, String password) {
        var ids = db.queryForList("delete from account_challenge where purpose=? and digest=? and expires_at>now() returning user_id",
                Integer.class,password==null?"VERIFY":"RESET",Credentials.digest(token));
        if (ids.isEmpty()) throw new BadRequestException("Invalid or expired code.");
        int id = ids.getFirst();
        if (password==null) db.update("update _user set verified=true where id=?", id);
        else {
            if (password.getBytes(StandardCharsets.UTF_8).length>72) throw new BadRequestException("Password exceeds 72 bytes.");
            db.update("update _user set password=?,updated_at=now(),updated_by='recovery' where id=?",encoder.encode(password),id);
            sessions.revokeAll(id);
        }
    }
}
