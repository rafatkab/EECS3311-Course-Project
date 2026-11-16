# Stage 2 — implemented domain and design patterns

F01–F10 and UC-11. This overview joins the feature diagrams; each stage2-fNN.md
contains its controller/service/repository sequence and validation details.

```mermaid
classDiagram
    User --> Course : createCourse / viewCourses
    Course --> LearningMaterial : addMaterial
    Course --> CourseChat : askQuestion
    Course --> StudyAssistantFacade : generateStudyResource
    CourseChat --> StudyAssistantFacade : answerQuestion
    StudyAssistantFacade --> ContentAgent
    StudyAssistantFacade --> PlanningAgent
    StudyAssistantFacade --> AssessmentAgent
    ContentAgent --> AIEngine : getInstance / generate
    PlanningAgent --> AIEngine : getInstance / generate
    AssessmentAgent --> AIEngine : getInstance / generate
    StudyAssistantFacade --> StudyResourceFactory
    StudyResourceFactory --> Summary : createResource
    StudyResourceFactory --> ConceptSet : createResource
    StudyResourceFactory --> StudyPlan : createResource
    StudyResourceFactory --> FlashcardDeck : createResource
    StudyResourceFactory --> Quiz : createResource
    StudyResource <|-- Summary
    StudyResource <|-- ConceptSet
    StudyResource <|-- StudyPlan
    StudyResource <|-- FlashcardDeck
    StudyResource <|-- Quiz
    LearningMaterial --> ContentAgent : getContent
    StudyPlan *-- StudySession
    PlanningAgent --> StudyProfile
    PlanningAgent --> StudyScheduler : allocate times
    PlanningAgent --> GradeRepository : previous scores and weak areas
    Quiz *-- QuizQuestion
    QuizAttempt --> Quiz : responses for one attempt
    Quiz --> QuizGradingService : submitQuiz / gradeQuiz
    QuizGradingService --> GradingStrategy : setStrategy per question
    GradingStrategy <|.. DeterministicGradingStrategy
    GradingStrategy <|.. AIGradingStrategy
    AIGradingStrategy --> AIEngine
    QuizGradingService --> GradeResult : weighted result
    GradeRepository --> GradeResult : saved results
    ScheduleSubject <|.. Course
    ScheduleSubject <|.. StudyPlan
    ScheduleSubject <|.. Quiz
    ScheduleObserver <|.. Calendar
    ScheduleSubject --> ScheduleObserver : attach / detach / notifyObservers
    Calendar --> CalendarEvent : update / viewEvents / addEvent / removeEvent
    Calendar --> PlanningRepository : stored projection
    Quiz --> QuizSchedule : explicit selected date
    CalendarService --> CalendarPersistence : atomic source and projection
    CalendarService --> PlanningLock : owner coordination
    class StudyAssistantFacade {
        <<Facade>>
        summarize()
        extractConcepts()
        answerQuestion()
        generateStudyPlan()
        generateFlashcards()
        generateQuiz()
    }
    class AIEngine {
        <<Singleton>>
        -AIEngine()
        getInstance()$
        generate()
    }
    class StudyResourceFactory {
        <<Simple Factory>>
        createResource()
    }
    class GradingStrategy {
        <<Strategy interface>>
        grade()
    }
    class ScheduleSubject {
        <<Observer subject interface>>
        attach()
        detach()
        notifyObservers()
    }
    class ScheduleObserver {
        <<Observer interface>>
        update(source)
    }
```

The Vaadin GUI and Java CLI use the same authenticated REST API. Application services
check ownership and coordinate agents/repositories. H2 persists the domain data;
local keys and database files remain ignored. Backend packages course, material,
resource, chat, ai, assessment, and planning contain the corresponding implementation.
Frontend course DTOs are API data, not duplicate backend pattern participants.

Five distinct planned patterns are implemented: Facade, Singleton, Simple Factory,
Strategy, and Observer. F10 completes Course/StudyPlan/Quiz as Observer subjects.
Generated topics and semantic grading require human review; source quotations and
deterministic scheduling/marks do not establish general model accuracy.
