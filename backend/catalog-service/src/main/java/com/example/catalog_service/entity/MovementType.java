package com.example.catalog_service.entity;

/** Why stock changed. Admin-made: RESTOCK, ADJUSTMENT, WRITE_OFF. System: RESERVATION, RELEASE, SALE, INITIAL. */
public enum MovementType {
    INITIAL, RESTOCK, ADJUSTMENT, WRITE_OFF, RESERVATION, RELEASE, SALE
}
