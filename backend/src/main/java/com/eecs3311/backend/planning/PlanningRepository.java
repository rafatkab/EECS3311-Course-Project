package com.eecs3311.backend.planning;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/** JDBC storage for the planning aggregate and its calendar projection. */
@Repository
public class PlanningRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public PlanningRepository(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc = jdbc; this.json = json; }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); } catch (java.io.IOException exception) { throw new IllegalStateException("Cannot encode planning data.", exception); }
    }
    private <T> T decode(String value, Class<T> type) {
        try { return json.readValue(value, type); } catch (java.io.IOException exception) { throw new IllegalStateException("Cannot read planning data.", exception); }
    }
    public Optional<StudyProfile> profile(UUID owner) {
        return jdbc.query("SELECT profile_json FROM study_profiles WHERE owner_id = ?", (row, index) -> decode(row.getString(1), StudyProfile.class), owner).stream().findFirst();
    }
    public void saveProfile(StudyProfile profile) { jdbc.update("MERGE INTO study_profiles (owner_id, profile_json) KEY(owner_id) VALUES (?, ?)", profile.ownerId(), encode(profile)); }
    public Optional<StudyPlan> plan(UUID owner, UUID course) {
        return jdbc.query("SELECT plan_json FROM study_plans WHERE owner_id = ? AND course_id = ?", (row, index) -> decode(row.getString(1), StudyPlan.class), owner, course).stream().findFirst();
    }
    public void savePlan(StudyPlan plan) {
        UUID owner = plan.getProfile().ownerId();
        // Remove the previous projection before changing the latest plan's primary key.
        jdbc.update("DELETE FROM calendar_events WHERE owner_id = ? AND course_id = ? AND type = 'STUDY'", owner, plan.getCourseId());
        jdbc.update("MERGE INTO study_plans (resource_id, owner_id, course_id, plan_json) KEY(course_id) VALUES (?, ?, ?, ?)",
                plan.getResourceId(), owner, plan.getCourseId(), encode(plan));
    }
    public List<CalendarEvent> events(UUID owner, Instant from, Instant to) {
        return jdbc.query("SELECT * FROM calendar_events WHERE owner_id = ? AND start_time < ? AND end_time > ? ORDER BY start_time, event_id", (row, index) ->
                new CalendarEvent(row.getObject("event_id", UUID.class), owner, row.getObject("course_id", UUID.class), row.getObject("plan_id", UUID.class),
                        row.getString("type"), row.getString("title"), row.getTimestamp("start_time").toInstant(), row.getTimestamp("end_time").toInstant(),
                        row.getString("source_kind"), row.getObject("quiz_id", UUID.class)),
                owner, Timestamp.from(to), Timestamp.from(from));
    }
    public void addEvent(CalendarEvent event) {
        jdbc.update("INSERT INTO calendar_events (event_id, owner_id, course_id, plan_id, type, title, start_time, end_time, source_kind, quiz_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                event.eventId(), event.ownerId(), event.courseId(), event.planId(), event.type(), event.title(), Timestamp.from(event.startTime()), Timestamp.from(event.endTime()), event.sourceKind(), event.quizId());
    }
    public boolean removeManualEvent(UUID owner, UUID course, UUID event) {
        return jdbc.update("DELETE FROM calendar_events WHERE event_id = ? AND owner_id = ? AND course_id = ? AND plan_id IS NULL AND source_kind = 'MANUAL'", event, owner, course) == 1;
    }
    public void replaceStudySessions(UUID owner, StudyPlan plan) {
        jdbc.update("DELETE FROM calendar_events WHERE owner_id = ? AND course_id = ? AND type = 'STUDY'", owner, plan.getCourseId());
        for (var session : plan.getSessions()) addEvent(new CalendarEvent(session.sessionId(), owner, plan.getCourseId(), plan.getResourceId(),
                "STUDY", session.topic(), session.startTime(), session.endTime()));
    }
    public Optional<CalendarEvent> event(UUID owner, UUID event) {
        return jdbc.query("SELECT * FROM calendar_events WHERE owner_id=? AND event_id=?", (r,i) -> new CalendarEvent(event,owner,r.getObject("course_id",UUID.class),r.getObject("plan_id",UUID.class),r.getString("type"),r.getString("title"),r.getTimestamp("start_time").toInstant(),r.getTimestamp("end_time").toInstant(),r.getString("source_kind"),r.getObject("quiz_id",UUID.class)),owner,event).stream().findFirst();
    }
    public void replaceCourseDates(com.eecs3311.backend.course.Course course, java.time.ZoneId zone) {
        // Stable IDs and an equality check make legacy backfill/profile-zone refresh idempotent.
        for (String type : List.of("COURSE_START","COURSE_END")) {
            UUID id=UUID.nameUUIDFromBytes((course.courseId()+":"+type).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var day=type.equals("COURSE_START")?course.startDate():course.endDate();
            Instant start=day.atStartOfDay(zone).toInstant(), end=day.plusDays(1).atStartOfDay(zone).toInstant();
            var previous=event(course.ownerId(),id);
            if(previous.isPresent() && previous.get().startTime().equals(start) && previous.get().endTime().equals(end)) continue;
            jdbc.update("DELETE FROM calendar_events WHERE event_id=? AND owner_id=?",id,course.ownerId());
            addEvent(new CalendarEvent(id,course.ownerId(),course.courseId(),null,type,type.equals("COURSE_START")?"Course starts":"Course ends",start,end,"COURSE",null));
        }
    }
    public void saveQuizSchedule(QuizSchedule schedule) {
        jdbc.update("MERGE INTO quiz_schedules(quiz_id,course_id,owner_id,title,start_time,end_time) KEY(quiz_id) VALUES(?,?,?,?,?,?)",schedule.quizId(),schedule.courseId(),schedule.ownerId(),schedule.title(),Timestamp.from(schedule.startTime()),Timestamp.from(schedule.endTime()));
    }
    public void removeQuizSchedule(UUID owner, UUID quiz) { jdbc.update("DELETE FROM quiz_schedules WHERE owner_id=? AND quiz_id=?",owner,quiz); }
    public void replaceQuizEvent(UUID owner, com.eecs3311.backend.assessment.Quiz quiz) {
        var schedule=quiz.getSchedule();
        if(schedule!=null && !owner.equals(schedule.ownerId())) throw new IllegalArgumentException("Quiz schedule ownership does not match.");
        jdbc.update("DELETE FROM calendar_events WHERE owner_id=? AND quiz_id=?",owner,quiz.getResourceId());
        if(schedule!=null) addEvent(new CalendarEvent(quiz.getResourceId(),owner,quiz.getCourseId(),null,"QUIZ",schedule.title(),schedule.startTime(),schedule.endTime(),"QUIZ",quiz.getResourceId()));
    }
}
