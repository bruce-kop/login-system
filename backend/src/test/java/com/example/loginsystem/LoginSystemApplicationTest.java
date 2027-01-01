package com.example.loginsystem;

import com.example.loginsystem.domain.LoginAudit;
import com.example.loginsystem.domain.RegisterAudit;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.LoginAuditRepository;
import com.example.loginsystem.repository.RegisterAuditRepository;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.state.SecurityStateStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:login;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "app.jwt.secret=0123456789abcdef0123456789abcdef",
        "app.admin.username=",
        "app.admin.email=",
        "app.admin.password="
})
@Transactional
class LoginSystemApplicationTest {
    @MockBean SecurityStateStore stateStore;
    @Autowired UserAccountRepository users;
    @Autowired LoginAuditRepository audits;
    @Autowired RegisterAuditRepository registerAudits;

    @Test
    void fullApplicationContextStartsWithJpaRepositories() {
        UserAccount saved = users.save(new UserAccount("alice", "bcrypt-placeholder", "alice@example.com"));
        LoginAudit audit = audits.save(new LoginAudit("alice", true, "127.0.0.1", "JUnit"));
        RegisterAudit registerAudit = registerAudits.save(
                new RegisterAudit("new-user", "SUCCESS", "127.0.0.1", "JUnit"));

        assertThat(saved.getId()).isPositive();
        assertThat(users.findByUsername("alice")).isPresent();
        assertThat(audit.getId()).isPositive();
        assertThat(audit.getCreatedAt()).isNotNull();
        assertThat(registerAudit.getId()).isPositive();
        assertThat(registerAudit.getCreatedAt()).isNotNull();
    }
}
