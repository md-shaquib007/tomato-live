package com.tomato.live.config;

import com.tomato.live.dao.UserDao;
import com.tomato.live.entity.Role;
import com.tomato.live.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final String DEV_FALLBACK_PASSWORD = "Admin@Tomato123";

    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final TomatoProperties properties;
    private final Environment environment;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.getAdmin().isSeedEnabled()) {
            return;
        }
        String email = properties.getAdmin().getEmail().trim().toLowerCase();
        if (userDao.existsByEmail(email)) {
            return;
        }

        String rawPassword = properties.getAdmin().getPassword();
        if (rawPassword == null || rawPassword.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("local", "test"))) {
                rawPassword = DEV_FALLBACK_PASSWORD;
                log.warn("ADMIN_PASSWORD not set; seeded local/test admin account with default dev password for email={}", email);
            } else {
                log.warn("ADMIN_PASSWORD not set in non-local profile; skipping initial admin seeding");
                return;
            }
        }

        UserEntity admin = new UserEntity();
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(rawPassword));
        admin.setRole(Role.ADMIN);
        userDao.save(admin);
        log.info("Seeded initial ADMIN account: email={}", email);
    }
}
