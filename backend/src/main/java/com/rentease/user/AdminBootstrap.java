package com.rentease.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the system owner (super admin) account on first start, from configuration. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;
    private final String name;

    public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder,
                          @Value("${app.bootstrap.admin-email}") String email,
                          @Value("${app.bootstrap.admin-password}") String password,
                          @Value("${app.bootstrap.admin-name}") String name) {
        this.users = users;
        this.encoder = encoder;
        this.email = email;
        this.password = password;
        this.name = name;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.SUPER_ADMIN)) return;
        AppUser admin = new AppUser();
        admin.setEmail(email);
        admin.setFullName(name);
        admin.setRole(Role.SUPER_ADMIN);
        admin.setPasswordHash(encoder.encode(password));
        users.save(admin);
        log.info("Created system owner account {} - change its password after the first sign-in", email);
    }
}
