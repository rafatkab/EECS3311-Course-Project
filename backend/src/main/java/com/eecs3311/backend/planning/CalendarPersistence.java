package com.eecs3311.backend.planning;

import com.eecs3311.backend.assessment.Quiz;
import com.eecs3311.backend.course.Course;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

/** Transactions cover source data and observer projection together; never an LLM request. */
@Service
public class CalendarPersistence {
    private final PlanningRepository repository;
    public CalendarPersistence(PlanningRepository repository) { this.repository=repository; }
    @Transactional public List<CalendarEvent> snapshot(UUID owner,List<Course> courses,Instant from,Instant to) {
        var calendar=new Calendar(owner,repository);
        for(var course:courses) {
            course.attach(calendar);
            try { course.notifyObservers(); } finally { course.detach(calendar); }
        }
        return calendar.viewEvents(from,to);
    }
    @Transactional public void saveQuiz(Quiz quiz,QuizSchedule schedule,UUID owner) {
        if(schedule==null) repository.removeQuizSchedule(owner,quiz.getResourceId());
        else repository.saveQuizSchedule(schedule);
        quiz.schedule(schedule);
        var calendar=new Calendar(owner,repository);
        quiz.attach(calendar);
        try { quiz.notifyObservers(); } finally { quiz.detach(calendar); }
    }
}
