package com.example.notification_service.dto;

import java.time.Instant;

public record ErrorResponse(Instant timestamp, int status, String message, String path) { }
