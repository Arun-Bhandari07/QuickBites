package com.quickbites.identity;

import com.quickbites.shared.ResourceNotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Customers {
    private final JdbcTemplate db;
    private final UserRepository users;
    Customers(JdbcTemplate db, UserRepository users) { this.db = db; this.users = users; }

    // The user row exists even when the first cart has yet to be created.
    @Transactional(propagation=Propagation.MANDATORY)
    public User lock(String name) {
        var ids = db.queryForList("select id from _user where user_name=? for update", Integer.class, name);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Account no longer exists.");
        return users.getReferenceById(ids.getFirst());
    }
}
