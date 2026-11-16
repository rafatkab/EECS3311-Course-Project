package com.eecs3311.backend.planning;

import java.time.Instant;
import java.util.UUID;

/** An explicit student-selected date; generating a practice quiz does not invent a deadline. */
public record QuizSchedule(UUID quizId, UUID courseId, UUID ownerId, String title, Instant startTime, Instant endTime) { }
