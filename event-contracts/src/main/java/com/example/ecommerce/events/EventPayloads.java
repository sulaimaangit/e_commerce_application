package com.example.ecommerce.events;

import tools.jackson.databind.ObjectMapper;

public final class EventPayloads {
    private EventPayloads() { }
    public static <T> T parse(EventEnvelope envelope, Class<T> type, ObjectMapper mapper) {
        try { return mapper.readValue(envelope.payload(), type); }
        catch (Exception exception) {
            throw new IllegalArgumentException("Invalid " + envelope.eventType() + " event payload", exception);
        }
    }
}
