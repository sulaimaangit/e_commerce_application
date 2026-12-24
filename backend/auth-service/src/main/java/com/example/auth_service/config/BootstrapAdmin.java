package com.example.auth_service.config;

import com.example.auth_service.entity.UserAuth;
import com.example.auth_service.repository.AuthRepo;
import com.example.auth_service.support.EmailPolicy;
import com.example.auth_service.support.PasswordPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator from ADMIN_EMAIL and ADMIN_PASSWORD when that account does not exist yet. An
 * unusable password stops the service: a shop whose administrator password is weak, or still the text from the example
 * file, is worse than one that does not start.
 */
@Lazy(false)
@Component
public class BootstrapAdmin implements CommandLineRunner {
    static final int PROD_MIN_LENGTH = 12;

    private final AuthRepo users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;
    private final boolean production;

    public BootstrapAdmin(AuthRepo users, PasswordEncoder encoder,
            @Value("${app.bootstrap-admin.email:}") String email,
            @Value("${app.bootstrap-admin.password:}") String password, Environment environment) {
        this.users = users;
        this.encoder = encoder;
        this.email = email == null ? "" : EmailPolicy.normalise(email);
        this.password = password == null ? "" : password;
        this.production = environment.acceptsProfiles(Profiles.of("prod"));
    }

    @Override
    public void run(String... args) {
        if (email.isEmpty() || password.isBlank() || users.existsByEmail(email)) return;
        String problem = problem(password, production);
        if (problem != null) throw new IllegalStateException("ADMIN_PASSWORD can't be used: " + problem);
        UserAuth admin = new UserAuth();
        admin.setName("Administrator");
        admin.setEmail(email);
        admin.setPassword(encoder.encode(password));
        admin.setRole("ROLE_ADMIN");
        admin.markEmailVerified();
        users.save(admin);
    }

    static String problem(String password, boolean production) {
        if (password.startsWith("replace-with") || password.startsWith("load-from")) {
            return "it is still the placeholder from the example file.";
        }
        if (production && password.length() < PROD_MIN_LENGTH) {
            return "production needs at least " + PROD_MIN_LENGTH + " characters.";
        }
        return PasswordPolicy.problem(password).orElse(null);
    }
}
