package com.example.loginsystem.service;

import com.example.loginsystem.domain.LoginAudit;
import com.example.loginsystem.repository.LoginAuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final LoginAuditRepository repository;

    public AuditService(LoginAuditRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String username, boolean success, RequestInfo requestInfo) {
        repository.save(new LoginAudit(username, success, requestInfo.ip(), requestInfo.userAgent()));
    }
}
