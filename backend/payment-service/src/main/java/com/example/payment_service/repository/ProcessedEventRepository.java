package com.example.payment_service.repository;

import com.example.payment_service.entity.ProcessedEvent;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
    default boolean claimIfNew(String eventId) {
        if (existsById(eventId)) return false;
        saveAndFlush(new ProcessedEvent(eventId, Instant.now()));
        return true;
    }
}
