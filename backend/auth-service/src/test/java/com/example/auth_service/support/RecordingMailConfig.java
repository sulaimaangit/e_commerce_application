package com.example.auth_service.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the real mail transport with a recorder (SMTP and SES are never contacted in tests). */
@TestConfiguration
public class RecordingMailConfig {
    @Bean
    @Primary
    RecordingMailSender recordingMailSender() {
        return new RecordingMailSender();
    }

}
