package com.rentease.user;

import com.rentease.common.Phones;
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
    private final String phone;
    private final String email;
    private final String password;
    private final String name;

    public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder,
                          @Value("${app.bootstrap.admin-phone}") String phone,
                          @Value("${app.bootstrap.admin-email:}") String email,
                          @Value("${app.bootstrap.admin-password}") String password,
                          @Value("${app.bootstrap.admin-name}") String name) {
        this.users = users;
        this.encoder = encoder;
        this.phone = Phones.normalize(phone, "");
        this.email = email;
        this.password = password;
        this.name = name;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var existing = users.findAll().stream().filter(u -> u.getRole() == Role.SUPER_ADMIN).findFirst();
        if (existing.isPresent()) {
            AppUser admin = existing.get();
            // Accounts created before phone sign-in get the configured phone number.
            if (admin.getPhone() == null && !users.existsByPhone(phone)) admin.setPhone(phone);
            return;
        }
        AppUser admin = new AppUser();
        admin.setPhone(phone);
        admin.setEmail(email);
        admin.setFullName(name);
        admin.setRole(Role.SUPER_ADMIN);
        admin.setPasswordHash(encoder.encode(password));
        users.save(admin);
        log.info("Created system owner account {} - change its password after the first sign-in", phone);
    }
}
