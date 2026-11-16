package com.eecs3311.backend.course;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.UUID;

@Service
public class CourseService {
    private final CourseRepository repository;
    private final com.eecs3311.backend.planning.PlanningRepository planning;
    private final com.eecs3311.backend.planning.PlanningLock lock;

    public CourseService(CourseRepository repository, com.eecs3311.backend.planning.PlanningRepository planning, com.eecs3311.backend.planning.PlanningLock lock) {
        this.repository = repository; this.planning=planning; this.lock=lock;
    }

    @Transactional
    public Course createCourse(String username, CreateCourseRequest request) {
        Course course = User.authenticated(username).createCourse(
                request.name(), request.description(), request.startDate(), request.endDate());
        return lock.run(course.ownerId(),()-> {
            repository.save(course);
            var calendar=new com.eecs3311.backend.planning.Calendar(course.ownerId(),planning);
            course.attach(calendar);
            try { course.notifyObservers(); } finally { course.detach(calendar); }
            return course;
        });
    }

    public List<Course> viewCourses(String username) {
        return User.authenticated(username).viewCourses(repository);
    }

    public Course getCourse(String username, UUID id) {
        return repository.findByIdAndOwner(id, User.authenticated(username).userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found."));
    }
}
