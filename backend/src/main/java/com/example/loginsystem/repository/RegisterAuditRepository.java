package com.example.loginsystem.repository;

import com.example.loginsystem.domain.RegisterAudit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegisterAuditRepository extends JpaRepository<RegisterAudit, Long> {
}
