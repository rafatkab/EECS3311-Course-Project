package com.eecs3311.course;

import java.time.Instant;
import java.util.*;

public final class CalendarData {
    private CalendarData() { }
    public record Event(UUID eventId,UUID courseId,UUID planId,String type,String title,Instant startTime,Instant endTime,String sourceKind,UUID quizId) {
        public boolean dateMarker() { return "COURSE".equals(sourceKind); }
        public boolean removable() { return "MANUAL".equals(sourceKind)||"QUIZ".equals(sourceKind); }
    }
    public record State(String zoneId,List<Course> courses,List<Event> events) { }
    public record Input(UUID courseId,String type,String title,Instant startTime,Instant endTime,UUID quizId) { }
}
