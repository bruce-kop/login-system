package com.example.loginsystem.service;

import com.example.loginsystem.domain.LoginAudit;
import com.example.loginsystem.domain.RegisterAudit;
import com.example.loginsystem.repository.LoginAuditRepository;
import com.example.loginsystem.repository.RegisterAuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final LoginAuditRepository repository;
    private final RegisterAuditRepository registerRepository;

    public AuditService(LoginAuditRepository repository, RegisterAuditRepository registerRepository) {
        this.repository = repository;
        this.registerRepository = registerRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String username, boolean success, RequestInfo requestInfo) {
        repository.save(new LoginAudit(username, success, requestInfo.ip(), requestInfo.userAgent()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRegistration(String username, String outcome, RequestInfo requestInfo) {
        registerRepository.save(new RegisterAudit(truncate(username, 64), outcome,
                requestInfo.ip(), requestInfo.userAgent()));
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
