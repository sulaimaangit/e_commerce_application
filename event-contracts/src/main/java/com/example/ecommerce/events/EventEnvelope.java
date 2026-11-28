package com.example.ecommerce.events;

import java.time.Instant;

public record EventEnvelope(String eventId, String eventType, String aggregateId, Instant occurredAt, String payload) { }
