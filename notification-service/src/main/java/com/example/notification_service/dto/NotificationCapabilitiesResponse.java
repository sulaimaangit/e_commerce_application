package com.example.notification_service.dto;

import java.util.List;

public record NotificationCapabilitiesResponse(String deliveryMode, List<String> events) { }
