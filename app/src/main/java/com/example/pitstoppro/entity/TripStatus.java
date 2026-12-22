package com.example.pitstoppro.entity;

/** Lifecycle states for a tracked, provisional, or recorded trip. */
public enum TripStatus {
    CANDIDATE,
    PENDING_CONFIRMATION,
    ACTIVE,
    COMPLETED,
    DISCARDED,
    CANCELLED
}
