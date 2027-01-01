package com.example.loginsystem.config;

import com.example.loginsystem.api.UsernameRules;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    public AdminBootstrap(UserAccountRepository repository, PasswordEncoder passwordEncoder, AppProperties properties) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.Admin admin = properties.admin();
        boolean allBlank = blank(admin.username()) && blank(admin.email()) && blank(admin.password());
        if (allBlank) {
            return;
        }
        if (blank(admin.username()) || blank(admin.email()) || blank(admin.password())) {
            throw new IllegalStateException("ADMIN_USERNAME, ADMIN_EMAIL and ADMIN_PASSWORD must be set together");
        }
        validate(admin);
        if (repository.count() != 0) {
            return;
        }
        repository.save(new UserAccount(admin.username(), passwordEncoder.encode(admin.password()), admin.email()));
    }

    private static void validate(AppProperties.Admin admin) {
        if (!admin.username().matches(UsernameRules.REGEX)) {
            throw new IllegalStateException("ADMIN_USERNAME does not satisfy the username policy");
        }
        if (!admin.password().matches("^(?=.*[A-Za-z])(?=.*\\d).{8,64}$")) {
            throw new IllegalStateException("ADMIN_PASSWORD does not satisfy the password policy");
        }
        try {
            InternetAddress address = new InternetAddress(admin.email(), true);
            address.validate();
            if (admin.email().length() > 128) {
                throw new AddressException("Email is too long");
            }
        } catch (AddressException exception) {
            throw new IllegalStateException("ADMIN_EMAIL is invalid");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
