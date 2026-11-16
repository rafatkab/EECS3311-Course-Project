package com.eecs3311.backend.planning;

import com.eecs3311.backend.ai.AiFailure;
import com.eecs3311.backend.assessment.QuizRepository;
import com.eecs3311.backend.course.*;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;

@Service
public class CalendarService {
    private final CourseService courses;
    private final PlanningRepository repository;
    private final QuizRepository quizzes;
    private final PlanningLock lock;
    private final CalendarPersistence persistence;
    public CalendarService(CourseService courses,PlanningRepository repository,QuizRepository quizzes,PlanningLock lock,CalendarPersistence persistence) {
        this.courses=courses;this.repository=repository;this.quizzes=quizzes;this.lock=lock;this.persistence=persistence;
    }
    public record State(String zoneId,List<Course> courses,List<CalendarEvent> events) { }
    public record Input(UUID courseId,String type,String title,Instant startTime,Instant endTime,UUID quizId) { }
    public State view(String user,Instant from,Instant to,UUID course) {
        range(from,to);
        UUID owner=User.authenticated(user).userId();
        return lock.run(owner,()-> {
            if(course!=null) courses.getCourse(user,course);
            var owned=courses.viewCourses(user);
            String zone=repository.profile(owner).map(StudyProfile::zoneId).orElse("UTC");
            var events=persistence.snapshot(owner,owned,from,to);
            return new State(zone,owned,events.stream().filter(e -> course==null||course.equals(e.courseId())).toList());
        });
    }
    public CalendarEvent add(String user,Input input) {
        if(input.courseId()==null) throw new AiFailure(400,"Choose a course for the event.");
        var course=courses.getCourse(user,input.courseId());
        return lock.run(course.ownerId(),()-> {
            String title=validate(course,input);
            if(input.quizId()!=null) {
                if(!"QUIZ".equals(input.type())) throw new AiFailure(400,"A saved quiz must use event type QUIZ.");
                var quiz=quizzes.find(course.courseId(),input.quizId()).orElseThrow(()->new AiFailure(404,"Quiz not found in this course."));
                conflicts(course.ownerId(),input,quiz.getResourceId());
                persistence.saveQuiz(quiz,new QuizSchedule(quiz.getResourceId(),course.courseId(),course.ownerId(),title,input.startTime(),input.endTime()),course.ownerId());
                return repository.event(course.ownerId(),quiz.getResourceId()).orElseThrow();
            }
            conflicts(course.ownerId(),input,null);
            var event=new CalendarEvent(UUID.randomUUID(),course.ownerId(),course.courseId(),null,input.type(),title,input.startTime(),input.endTime());
            new Calendar(course.ownerId(),repository).addEvent(event);
            return event;
        });
    }
    public void remove(String user,UUID id) {
        UUID owner=User.authenticated(user).userId();
        lock.run(owner,()-> {
            var event=repository.event(owner,id).orElseThrow(()->new AiFailure(404,"Calendar event not found."));
            courses.getCourse(user,event.courseId());
            if(event.sourceKind().equals("QUIZ")) {
                var quiz=quizzes.find(event.courseId(),event.quizId()).orElseThrow(()->new AiFailure(404,"Quiz not found."));
                persistence.saveQuiz(quiz,null,owner);
            } else if(!new Calendar(owner,repository).removeEvent(event.courseId(),id)) {
                throw new AiFailure(400,"Course dates are managed by the course. Generated study sessions are managed by regenerating the study plan.");
            }
            return null;
        });
    }
    public void removeForCourse(String user,UUID course,UUID id) {
        var owned=courses.getCourse(user,course);
        if(repository.event(owned.ownerId(),id).filter(e -> course.equals(e.courseId())).isEmpty()) throw new AiFailure(404,"Calendar event not found in this course.");
        remove(user,id);
    }
    private String validate(Course course,Input input) {
        String title=input.title()==null?"":input.title().strip();
        if(!Set.of("BUSY","EXAM","QUIZ","ASSIGNMENT","DEADLINE").contains(input.type()==null?"":input.type()) || title.isEmpty() || title.length()>120
                || input.startTime()==null || input.endTime()==null || !input.endTime().isAfter(input.startTime())
                || Duration.between(input.startTime(),input.endTime()).compareTo(Duration.ofSeconds(1))<0
                || Duration.between(input.startTime(),input.endTime()).compareTo(Duration.ofDays(7))>0)
            throw new AiFailure(400,"Choose a valid event type, a title up to 120 characters, and a duration between 1 second and 7 days.");
        ZoneId zone=ZoneId.of(repository.profile(course.ownerId()).map(StudyProfile::zoneId).orElse("UTC"));
        if(input.startTime().isBefore(course.startDate().atStartOfDay(zone).toInstant()) || input.endTime().isAfter(course.endDate().plusDays(1).atStartOfDay(zone).toInstant()))
            throw new AiFailure(400,"Event dates must fall within the selected course dates in your calendar time zone.");
        return title;
    }
    private void conflicts(UUID owner,Input input,UUID except) {
        // A new real-world commitment may supersede an old generated plan. Keep the
        // commitment and let regeneration relocate sessions; other commitments conflict.
        if(repository.events(owner,input.startTime(),input.endTime()).stream().anyMatch(e -> !e.dateMarker() && !e.type().equals("STUDY") && !e.eventId().equals(except)))
            throw new AiFailure(409,"This event overlaps an existing academic or busy event. Choose another time.");
    }
    private void range(Instant from,Instant to) {
        if(from==null || to==null || !to.isAfter(from) || Duration.between(from,to).compareTo(Duration.ofDays(366))>0)
            throw new AiFailure(400,"Choose a calendar range of up to 366 days.");
    }
}
