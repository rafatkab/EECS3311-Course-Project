package com.eecs3311.backend.planning;

import com.eecs3311.backend.assessment.*;
import com.eecs3311.backend.course.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:calendar-tests;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class CalendarApiTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CourseService courses;
    @Autowired QuizRepository quizzes;
    @Autowired CalendarPersistence persistence;
    @MockitoSpyBean PlanningRepository repository;
    UUID course,other,owner,quiz;
    final Instant start=Instant.parse("2027-01-04T18:00:00Z"),end=start.plusSeconds(3600);
    @BeforeEach void setup() throws Exception {
        reset(repository);jdbc.update("DELETE FROM courses");jdbc.update("DELETE FROM study_profiles");
        owner=User.authenticated("alice").userId();course=create("alice","Biology");other=create("alice","Design");create("bob","Private course");
        quiz=UUID.randomUUID();
        var questions=List.of(new QuizQuestion(UUID.randomUUID(),QuizRequest.Type.MULTIPLE_CHOICE,"Which is correct?",List.of("A","B","C","D"),"A",List.of(),1));
        quizzes.save(new Quiz(quiz,course,Instant.now(),new QuizRequest(1,QuizRequest.Difficulty.EASY,List.of(QuizRequest.Type.MULTIPLE_CHOICE),List.of(),""),questions,"fixture",0,0,0));
    }
    UUID create(String user,String name) {return courses.createCourse(user,new CreateCourseRequest(name,"Course description",LocalDate.of(2026,9,1),LocalDate.of(2027,4,30))).courseId();}
    JsonNode view(String user,String from,String to,UUID filter) throws Exception {
        var request=get("/api/calendar").param("from",from).param("to",to).with(user(user));if(filter!=null)request.param("course",filter.toString());
        return json.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    String input(UUID id,String type,String title,Instant from,Instant to,UUID savedQuiz) throws Exception {
        var map=new LinkedHashMap<String,Object>();map.put("courseId",id);map.put("type",type);map.put("title",title);map.put("startTime",from);map.put("endTime",to);map.put("quizId",savedQuiz);return json.writeValueAsString(map);
    }
    org.springframework.test.web.servlet.ResultActions add(UUID id,String type,Instant from,Instant to,UUID savedQuiz) throws Exception {
        return mvc.perform(post("/api/calendar/events").with(user("alice")).with(csrf()).contentType("application/json").content(input(id,type,"Academic event",from,to,savedQuiz)));
    }
    @Test void dashboardCombinesOwnedCoursesAndFiltersWithoutLeakingOtherStudents() throws Exception {
        var state=view("alice","2026-09-01T00:00:00Z","2027-05-01T00:00:00Z",null);
        assertThat(state.path("courses")).hasSize(2);assertThat(state.path("events")).hasSize(4);assertThat(state.path("zoneId").asText()).isEqualTo("UTC");
        var filtered=view("alice","2026-09-01T00:00:00Z","2027-05-01T00:00:00Z",course);
        assertThat(filtered.path("events")).hasSize(2);for(var e:filtered.path("events"))assertThat(e.path("courseId").asText()).isEqualTo(course.toString());
        assertThat(view("new-user","2027-01-01T00:00:00Z","2027-02-01T00:00:00Z",null).path("events")).isEmpty();
    }
    @Test void manualAssignmentsAndDeadlinesPersistAndCanBeRemoved() throws Exception {
        var created=add(course,"ASSIGNMENT",start,end,null).andExpect(status().isOk()).andReturn();
        String id=json.readTree(created.getResponse().getContentAsString()).path("eventId").asText();
        add(course,"DEADLINE",end,end.plusSeconds(1800),null).andExpect(status().isOk());
        assertThat(view("alice",start.toString(),end.plusSeconds(1800).toString(),null).path("events")).hasSize(2);
        mvc.perform(delete("/api/calendar/events/"+id).with(user("alice")).with(csrf())).andExpect(status().isOk());
        mvc.perform(delete("/api/calendar/events/"+id).with(user("alice")).with(csrf())).andExpect(status().isNotFound());
    }
    @Test void overlapIsRejectedAcrossCoursesButAdjacentTimesAreAllowed() throws Exception {
        add(course,"BUSY",start,end,null).andExpect(status().isOk());
        add(other,"EXAM",start.plusSeconds(600),end.plusSeconds(600),null).andExpect(status().isConflict());
        add(other,"EXAM",end,end.plusSeconds(3600),null).andExpect(status().isOk());
    }
    @Test void newCommitmentsCanReplacePreviouslyAvailableStudyTime() throws Exception {
        repository.addEvent(new CalendarEvent(UUID.randomUUID(),owner,course,null,"STUDY","Saved study session",start,end,"STUDY_PLAN",null));
        add(course,"BUSY",start,end,null).andExpect(status().isOk());
        assertThat(repository.events(owner,start,end)).hasSize(2);
    }
    @Test void invalidTypesTitlesDatesDurationAndCourseBoundsAreRejected() throws Exception {
        add(course,"STUDY",start,end,null).andExpect(status().isBadRequest());
        add(course,"EXAM",end,start,null).andExpect(status().isBadRequest());
        add(course,"EXAM",start,start.plus(Duration.ofDays(8)),null).andExpect(status().isBadRequest());
        add(course,"EXAM",Instant.parse("2028-01-01T10:00:00Z"),Instant.parse("2028-01-01T11:00:00Z"),null).andExpect(status().isBadRequest());
        mvc.perform(post("/api/calendar/events").with(user("alice")).with(csrf()).contentType("application/json").content(input(course,"BUSY"," ",start,end,null))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/calendar/events").with(user("alice")).with(csrf()).contentType("application/json").content("{}")).andExpect(status().isBadRequest());
    }
    @Test void rangesOwnershipAuthenticationAndCsrfAreEnforced() throws Exception {
        mvc.perform(get("/api/calendar").param("from",start.toString()).param("to",end.toString())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/calendar").with(user("alice")).param("from",start.toString()).param("to",start.plus(Duration.ofDays(367)).toString())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").with(user("alice")).param("from",end.toString()).param("to",start.toString())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").with(user("bob")).param("from",start.toString()).param("to",end.toString()).param("course",course.toString())).andExpect(status().isNotFound());
        mvc.perform(post("/api/calendar/events").with(user("alice")).contentType("application/json").content(input(course,"BUSY","Title",start,end,null))).andExpect(status().isForbidden());
        mvc.perform(post("/api/calendar/events").with(user("bob")).with(csrf()).contentType("application/json").content(input(course,"BUSY","Title",start,end,null))).andExpect(status().isNotFound());
        String id=json.readTree(add(course,"BUSY",start,end,null).andReturn().getResponse().getContentAsString()).path("eventId").asText();
        mvc.perform(delete("/api/calendar/events/"+id).with(user("bob")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/calendar/events/"+id).with(user("alice"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/courses/"+other+"/calendar-events/"+id).with(user("alice")).with(csrf())).andExpect(status().isNotFound());
    }
    @Test void courseMarkersCannotBeRemovedOrBlockTimedEvents() throws Exception {
        var state=view("alice","2026-09-01T00:00:00Z","2026-09-02T00:00:00Z",course);
        String id=state.path("events").get(0).path("eventId").asText();
        mvc.perform(delete("/api/calendar/events/"+id).with(user("alice")).with(csrf())).andExpect(status().isBadRequest());
        add(course,"BUSY",Instant.parse("2026-09-01T09:00:00Z"),Instant.parse("2026-09-01T10:00:00Z"),null).andExpect(status().isOk());
    }
    @Test void oldCoursesBackfillIdempotentlyAndFollowProfileTimeZone() throws Exception {
        jdbc.update("DELETE FROM calendar_events WHERE source_kind='COURSE'");
        var profile=new StudyProfile(owner,60,"Practice","Evenings","America/Toronto",List.of(new StudyProfile.Availability(DayOfWeek.MONDAY,LocalTime.of(18,0),LocalTime.of(19,0))));repository.saveProfile(profile);
        for(int i=0;i<2;i++) {
            var state=view("alice","2026-09-01T04:00:00Z","2026-09-02T04:00:00Z",course);
            assertThat(state.path("events")).hasSize(1);assertThat(state.path("events").get(0).path("startTime").asText()).isEqualTo("2026-09-01T04:00:00Z");
            assertThat(state.path("zoneId").asText()).isEqualTo("America/Toronto");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM calendar_events WHERE owner_id=?",Integer.class,owner)).isEqualTo(4);
    }
    @Test void savedQuizSchedulingReschedulingAndUnschedulingUseObserverProjection() throws Exception {
        add(course,"QUIZ",start,end,quiz).andExpect(status().isOk()).andExpect(jsonPath("$.sourceKind").value("QUIZ"));
        add(course,"QUIZ",end,end.plusSeconds(3600),quiz).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM calendar_events WHERE quiz_id=?",Integer.class,quiz)).isEqualTo(1);
        assertThat(repository.event(owner,quiz).orElseThrow().startTime()).isEqualTo(end);
        mvc.perform(delete("/api/calendar/events/"+quiz).with(user("alice")).with(csrf())).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_schedules WHERE quiz_id=?",Integer.class,quiz)).isZero();
        assertThat(quizzes.find(course,quiz)).isPresent();
    }
    @Test void wrongCourseQuizAndInvalidQuizTypeAreRejected() throws Exception {
        add(other,"QUIZ",start,end,quiz).andExpect(status().isNotFound());
        add(course,"EXAM",start,end,quiz).andExpect(status().isBadRequest());
        add(course,"QUIZ",start,end,UUID.randomUUID()).andExpect(status().isNotFound());
    }
    @Test void observerFailureRollsBackQuizSourceAndKeepsPreviousEvent() throws Exception {
        add(course,"QUIZ",start,end,quiz).andExpect(status().isOk());
        doThrow(new IllegalStateException("observer failure")).when(repository).replaceQuizEvent(eq(owner),any(Quiz.class));
        var value=quizzes.find(course,quiz).orElseThrow();
        assertThatThrownBy(()->persistence.saveQuiz(value,new QuizSchedule(quiz,course,owner,"Changed",end,end.plusSeconds(3600)),owner)).hasMessageContaining("observer failure");
        assertThat(repository.event(owner,quiz).orElseThrow().startTime()).isEqualTo(start);
        assertThat(jdbc.queryForObject("SELECT title FROM quiz_schedules WHERE quiz_id=?",String.class,quiz)).isEqualTo("Academic event");
    }
    @Test void courseCreationRollsBackWhenItsObserverFails() {
        doThrow(new IllegalStateException("observer failure")).when(repository).replaceCourseDates(any(Course.class),any(ZoneId.class));
        assertThatThrownBy(()->create("alice","Must roll back")).hasMessageContaining("observer failure");
        assertThat(courses.viewCourses("alice")).hasSize(2);
    }
    @Test void attachDetachAndNotifyAreRealForCourseAndQuiz() {
        var subject=courses.getCourse("alice",course);var count=new java.util.concurrent.atomic.AtomicInteger();ScheduleObserver observer=source -> count.incrementAndGet();
        subject.attach(observer);subject.notifyObservers();subject.detach(observer);subject.notifyObservers();
        var saved=quizzes.find(course,quiz).orElseThrow();saved.attach(observer);saved.notifyObservers();saved.detach(observer);saved.notifyObservers();
        assertThat(count.get()).isEqualTo(2);
    }
    @Test void scheduledQuizAndAssignmentDeadlinesConstrainStudyScheduling() throws Exception {
        var profile=new StudyProfile(owner,180,"Practice","Evenings","UTC",List.of(new StudyProfile.Availability(DayOfWeek.MONDAY,LocalTime.of(18,0),LocalTime.of(21,0))));
        for(String type:List.of("QUIZ","ASSIGNMENT","DEADLINE")) {
            var event=new CalendarEvent(UUID.randomUUID(),owner,course,null,type,"Deadline",start.plusSeconds(3600),start.plusSeconds(5400));
            var times=new StudyScheduler().allocate(course,profile,new PlanRequest(LocalDate.of(2027,1,4),LocalDate.of(2027,1,4),30,2,""),List.of(event),Instant.parse("2027-01-04T00:00:00Z"));
            assertThat(times).containsExactly(start,start.plusSeconds(1800));
        }
    }
}
