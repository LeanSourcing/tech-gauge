package com.lean.techgauge.user;

import com.lean.techgauge.common.InvalidFieldException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first technical administrator at startup from {@code TECHGAUGE_ADMIN_EMAIL} and
 * {@code TECHGAUGE_ADMIN_PASSWORD}, when no active technical administrator exists. The password is temporary.
 * Credentials never come from code or from files in Git.
 */
@Component
class FirstAdministratorInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdministratorInitializer.class);

    private final UserService service;
    private final String email;
    private final String password;

    FirstAdministratorInitializer(UserService service,
            @Value("${techgauge.admin.email:}") String email,
            @Value("${techgauge.admin.password:}") String password) {
        this.service = service;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isEmpty()) {
            if (!service.hasActiveAdministrator()) {
                log.warn("No active technical administrator exists. Set TECHGAUGE_ADMIN_EMAIL and "
                        + "TECHGAUGE_ADMIN_PASSWORD to create one at startup.");
            }
            return;
        }
        if (!email.strip().matches(UserRules.EMAIL) || email.strip().length() > UserRules.EMAIL_MAX_LENGTH) {
            throw new IllegalStateException("TECHGAUGE_ADMIN_EMAIL is not a valid email address.");
        }
        if (password.length() < UserRules.PASSWORD_MIN_LENGTH || password.length() > UserRules.PASSWORD_MAX_LENGTH) {
            throw new IllegalStateException("TECHGAUGE_ADMIN_PASSWORD must have %d to %d characters."
                    .formatted(UserRules.PASSWORD_MIN_LENGTH, UserRules.PASSWORD_MAX_LENGTH));
        }
        try {
            service.createFirstAdministrator(email, password, "Technical", "Administrator");
        } catch (InvalidFieldException invalid) {
            throw new IllegalStateException("TECHGAUGE_ADMIN_PASSWORD " + invalid.getViolations().getFirst().message()
                    + ".", invalid);
        }
    }
}
