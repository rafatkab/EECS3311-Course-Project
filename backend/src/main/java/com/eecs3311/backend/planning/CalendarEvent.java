package com.eecs3311.backend.planning;

import java.time.Instant;
import java.util.UUID;

public record CalendarEvent(UUID eventId, UUID ownerId, UUID courseId, UUID planId, String type, String title, Instant startTime, Instant endTime,
                            String sourceKind, UUID quizId) {
    public CalendarEvent(UUID eventId, UUID ownerId, UUID courseId, UUID planId, String type, String title, Instant startTime, Instant endTime) {
        this(eventId, ownerId, courseId, planId, type, title, startTime, endTime, planId == null ? "MANUAL" : "STUDY_PLAN", null);
    }
    public boolean dateMarker() { return sourceKind.equals("COURSE"); }
}
