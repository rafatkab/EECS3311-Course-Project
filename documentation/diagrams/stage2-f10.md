# F10 — Calendar

References: Stage 1 F10, UC-10, SD06, Task 4, and the original UML.
The original diagrams are preserved. The dashboard now opens month, week, or
agenda views covering the student's courses, with navigation and course filtering.

```mermaid
classDiagram
    MainView --> CalendarPanel : dashboard Calendar button
    CalendarPanel --> CourseApi
    StudyPlannerCli --> CalendarController
    CourseApi --> CalendarController
    CalendarController --> CalendarService : view / add / remove
    CalendarService --> CourseService : ownership
    CalendarService --> QuizRepository : selected saved quiz
    CalendarService --> PlanningLock : coordinate with plan generation
    CalendarService --> CalendarPersistence : transaction
    CalendarPersistence --> Course : backfill date markers
    CalendarPersistence --> Quiz : schedule or unschedule
    CourseService --> Course : notify after creation
    ScheduleSubject <|.. Course
    ScheduleSubject <|.. StudyPlan
    ScheduleSubject <|.. Quiz
    ScheduleObserver <|.. Calendar
    ScheduleSubject --> ScheduleObserver : notifyObservers
    Calendar --> PlanningRepository : store event projection
    CalendarPersistence --> PlanningRepository : source and projection transaction
    PlanningRepository --> QuizSchedule : explicit quiz date
    PlanningRepository --> CalendarEvent
    StudyScheduler --> CalendarEvent : conflicts and academic deadlines
    class ScheduleSubject {
        attach(observer)
        detach(observer)
        notifyObservers()
    }
    class ScheduleObserver {
        <<interface>>
        update(source)
    }
    class Calendar {
        viewEvents(from, to)
        addEvent(event)
        removeEvent(course, event)
        update(source)
    }
    class Quiz {
        schedule(details)
        getSchedule()
        notifyObservers()
    }
```

```mermaid
sequenceDiagram
    actor Student
    participant UI as CalendarPanel / CLI
    participant Service as CalendarService
    participant Source as Course / Quiz / StudyPlan
    participant Calendar as Calendar observer
    participant DB as H2 repositories
    Student->>UI: Open calendar, period and course filter
    UI->>Service: view(from, to, optional course)
    Service->>Service: Authenticate, validate range, acquire owner lock
    Service->>Source: Course.attach(Calendar); notifyObservers()
    Source->>Calendar: update(course)
    Calendar->>DB: Idempotent course-date projection in profile zone
    Service->>Calendar: viewEvents(from, to)
    Calendar->>DB: Read all owned events in range
    DB-->>UI: Courses, zone, filtered events
    UI-->>Student: Month / week / agenda
    Student->>UI: Add event or schedule a saved quiz
    UI->>Service: Course, type, title, start/end, optional quiz
    Service->>Service: Ownership, criteria, course bounds, conflicts
    alt Manual academic or busy event
        Service->>Calendar: addEvent(valid event)
        Calendar->>DB: Insert manual event
    else Saved quiz
        Service->>DB: Save QuizSchedule in transaction
        Service->>Source: Quiz.schedule(details); attach(Calendar); notifyObservers()
        Source->>Calendar: update(quiz)
        Calendar->>DB: Replace this quiz's event in same transaction
    end
    UI-->>Student: Updated calendar, or error with form preserved
    Student->>UI: Remove manual event / unschedule quiz
    UI->>Service: remove(event)
    alt Manual event
        Service->>Calendar: removeEvent(course, event)
        Calendar->>DB: Delete owned manual event
    else Linked quiz
        Service->>DB: Delete QuizSchedule
        Service->>Source: schedule(null); notifyObservers()
        Source->>Calendar: update(quiz)
        Calendar->>DB: Remove quiz projection atomically
    else Course date / generated study session
        Service-->>Student: Explain which source manages the event
    end
```

The existing F06 sequence still handles StudyPlan notifications. Course, StudyPlan,
and Quiz now all implement ScheduleSubject. Calendar.update accepts a ScheduleSubject
instead of only StudyPlan, checks the concrete source, and updates its projection.
Each operation attaches and detaches its observer; no global mutable subscription
registry is needed. Course is now a class with immutable course fields and a transient
observer set instead of a record. Its existing accessors and API JSON stay compatible.

Course start/end dates are all-day markers, not blocked time. Creation saves the
course and its markers together. A calendar read fills missing markers for older
courses and refreshes them after a profile-zone change; stable IDs prevent duplicates.
Quiz generation does not invent a date. Scheduling a saved quiz stores QuizSchedule
and its event together; rescheduling replaces the same event, and unscheduling keeps
the quiz and its attempts. Failures roll back source and projection together.

Manual event types are BUSY, EXAM, QUIZ, ASSIGNMENT, and DEADLINE. Titles are required
and at most 120 characters; events must last at least one second and at most seven
days, within course dates. Overlapping academic/busy events across owned courses
are rejected; adjacent events are allowed. A new commitment may overlap old study
sessions; the UI flags it until regeneration. Course markers do not cause conflicts.
Generated study sessions and course markers cannot be removed independently.
Existing study plans remain unchanged; regenerate a plan to use calendar changes.
The scheduler avoids timed events and finishes before an upcoming exam, quiz,
assignment, or deadline in the requested period.

The calendar uses the saved study-profile zone, or UTC before a profile exists.
The browser rejects missing/ambiguous local times at daylight-saving transitions;
CLI callers supply explicit UTC offsets via ISO instants. Date markers use local
midnight boundaries, including 23/25-hour days. Read ranges are bounded to 366 days.
Every route checks ownership; writes require CSRF and share the existing planning
lock. GUI calls run in the background and retain inputs on failure.

F10 is hybrid through F06's AI-selected topics and activities. Calendar views,
event changes, validation, and slot allocation are deterministic and require no
additional model calls. This follows F06's implemented division of responsibilities.
There is no new design pattern or dependency. Course editing/deletion, recurring
events, external calendar sync, and automatic date extraction are outside this feature.

Checks: CalendarApiTests plus existing planning/grading regressions; production
frontend build; `scripts/verify-f01.ps1 -IncludeF10` for browser/CLI and restart checks.
`scripts/verify-f06-live.ps1 -IncludeF10` verified that real Ollama generation and
regeneration project the latest session IDs into the dashboard calendar.
