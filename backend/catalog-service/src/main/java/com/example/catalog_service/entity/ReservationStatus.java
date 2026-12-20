package com.example.catalog_service.entity;

public enum ReservationStatus {
    RESERVED,
    RELEASED,
    /** The order was confirmed, so these units are sold and no longer held. */
    COMMITTED
}
