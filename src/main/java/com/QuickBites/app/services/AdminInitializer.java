package com.QuickBites.app.services;

import com.QuickBites.app.entities.User;
import com.QuickBites.app.enums.RoleName;
import com.QuickBites.app.repositories.UserRepository;
import com.QuickBites.app.repositories.UserRoleRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminInitializer implements ApplicationRunner {
    private final UserRepository users;
    private final UserRoleRepository roles;
    private final PasswordEncoder encoder;
    private final String password;

    public AdminInitializer(UserRepository users, UserRoleRepository roles, PasswordEncoder encoder,
                            @Value("${core.admin-password:}") String password) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (password.isBlank() || users.findByUserName("admin").isPresent()) return;
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("CORE_ADMIN_PASSWORD requires at least 12 characters and at most 72 bytes");
        }
        User admin = new User();
        admin.setUserName("admin");
        admin.setFirstName("QuickBites");
        admin.setLastName("Admin");
        admin.setEmail("admin@quickbites.invalid");
        admin.setPassword(encoder.encode(password));
        admin.getRoles().add(roles.findByRole(RoleName.ROLE_ADMIN.name()).orElseThrow());
        users.save(admin);
    }
}
