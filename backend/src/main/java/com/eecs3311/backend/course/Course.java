package com.eecs3311.backend.course;
import com.eecs3311.backend.planning.StudyPlan;
import com.eecs3311.backend.planning.PlanRequest;
import com.eecs3311.backend.planning.Calendar;
import com.eecs3311.backend.planning.StudyProfile;

import com.eecs3311.backend.material.LearningMaterial;
import com.eecs3311.backend.chat.CourseChat;
import com.eecs3311.backend.ai.ContentAgent;
import java.util.List;
import com.eecs3311.backend.resource.ConceptSet;
import com.eecs3311.backend.ai.StudyAssistantFacade;
import com.eecs3311.backend.resource.Summary;
import com.eecs3311.backend.resource.StudyResource;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Immutable course owned by one student; dates are inclusive. */
public final class Course implements com.eecs3311.backend.planning.ScheduleSubject {
    private final UUID courseId, ownerId;
    private final String name, description;
    private final LocalDate startDate, endDate;
    private final Instant createdAt;
    private final java.util.Set<com.eecs3311.backend.planning.ScheduleObserver> observers = new java.util.LinkedHashSet<>();
    @com.fasterxml.jackson.annotation.JsonProperty public UUID courseId() { return courseId; }
    @com.fasterxml.jackson.annotation.JsonProperty public UUID ownerId() { return ownerId; }
    @com.fasterxml.jackson.annotation.JsonProperty public String name() { return name; }
    @com.fasterxml.jackson.annotation.JsonProperty public String description() { return description; }
    @com.fasterxml.jackson.annotation.JsonProperty public LocalDate startDate() { return startDate; }
    @com.fasterxml.jackson.annotation.JsonProperty public LocalDate endDate() { return endDate; }
    @com.fasterxml.jackson.annotation.JsonProperty public Instant createdAt() { return createdAt; }
    @Override public void attach(com.eecs3311.backend.planning.ScheduleObserver observer) { observers.add(java.util.Objects.requireNonNull(observer)); }
    @Override public void detach(com.eecs3311.backend.planning.ScheduleObserver observer) { observers.remove(observer); }
    @Override public void notifyObservers() { List.copyOf(observers).forEach(observer -> observer.update(this)); }
    public com.eecs3311.backend.assessment.Quiz generateStudyResource(com.eecs3311.backend.assessment.QuizRequest request,
            List<LearningMaterial> materials, StudyAssistantFacade assistant) { return assistant.generateQuiz(this, request, materials); }
    public com.eecs3311.backend.assessment.FlashcardDeck generateStudyResource(com.eecs3311.backend.assessment.FlashcardRequest request,
            List<LearningMaterial> materials, StudyAssistantFacade assistant) {
        return assistant.generateFlashcards(this, request, materials);
    }
    public StudyPlan generateStudyResource(StudyProfile profile,
            Calendar calendar, PlanRequest request, List<LearningMaterial> materials, StudyAssistantFacade assistant) {
        return assistant.generateStudyPlan(this, profile, calendar, request, materials);
    }
    public ContentAgent.AnswerDraft askQuestion(String question,
            CourseChat chat, List<LearningMaterial> materials, StudyAssistantFacade assistant) {
        if (!courseId.equals(chat.course().courseId())) throw new IllegalArgumentException("The chat does not belong to this course.");
        return chat.askQuestion(question, materials, assistant);
    }
    /** Stage 1 F02: create a material belonging to this course. */
    public LearningMaterial addMaterial(String fileName, String fileType, long sizeBytes, String text) {
        return new LearningMaterial(UUID.randomUUID(), courseId, fileName, fileType, sizeBytes, Instant.now(), text);
    }

    /** Stage 1 F03: request a resource for a material associated with this course. */
    public Summary generateStudyResource(LearningMaterial material, StudyAssistantFacade assistant) {
        if (!courseId.equals(material.courseId())) throw new IllegalArgumentException("The material does not belong to this course.");
        return assistant.summarize(material);
    }

    /** SD02 selects the requested concrete study resource through the facade. */
    public StudyResource generateStudyResource(String type, LearningMaterial material, StudyAssistantFacade assistant) {
        if (!courseId.equals(material.courseId())) throw new IllegalArgumentException("The material does not belong to this course.");
        return switch (type) {
            case "Summary" -> assistant.summarize(material);
            case "ConceptSet" -> assistant.extractConcepts(material);
            default -> throw new IllegalArgumentException("This resource type is not implemented.");
        };
    }

    public Course(UUID courseId, UUID ownerId, String name, String description, LocalDate startDate, LocalDate endDate, Instant createdAt) {
        if (courseId == null || ownerId == null || createdAt == null) {
            throw new IllegalArgumentException("A course requires an identity and owner.");
        }
        name = name == null ? "" : name.strip();
        description = description == null ? "" : description.strip();
        if (name.isBlank() || name.length() > 120) {
            throw new IllegalArgumentException("Course name is required and must be 120 characters or fewer.");
        }
        if (description.isBlank() || description.length() > 2000) {
            throw new IllegalArgumentException("Description is required and must be 2000 characters or fewer.");
        }
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Choose valid dates; end date must be on or after start date.");
        }
        this.courseId=courseId; this.ownerId=ownerId; this.name=name; this.description=description;
        this.startDate=startDate; this.endDate=endDate; this.createdAt=createdAt;
    }
}
