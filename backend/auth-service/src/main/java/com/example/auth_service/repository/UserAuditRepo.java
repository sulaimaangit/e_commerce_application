package com.example.auth_service.repository;

import com.example.auth_service.entity.UserAudit;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAuditRepo extends JpaRepository<UserAudit, Long> {
    List<UserAudit> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);
}
