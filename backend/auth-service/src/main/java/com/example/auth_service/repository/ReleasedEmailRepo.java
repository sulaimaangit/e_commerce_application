package com.example.auth_service.repository;

import com.example.auth_service.entity.ReleasedEmail;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReleasedEmailRepo extends JpaRepository<ReleasedEmail, String> {
}
