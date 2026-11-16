# Stage 2 diagrams

These are updated versions of all eight Stage 1 UMLet diagrams, based on the current Java implementation. The originals in the three parent folders are unchanged. The style is plain black and white.

Open **UXF** in UMLet to view or edit. Sequence files contain separate frames for related flows, read from top to bottom. Some diagrams are large; zoom in to read the messages and class members.

| Stage 1 diagram | Updated editable file | What changed |
|---|---|---|
| SD01 | [UXF](<Sequence diagrams/SD01.uxf>) | F01/F02 now show REST calls, ownership checks, validation, repositories, H2, and course-date notifications. |
| SD02 | [UXF](<Sequence diagrams/SD02.uxf>) | F03–F05 include saved results, source checks, bounded repairs, passage retrieval, chat history, and failure handling. |
| SD03 | [UXF](<Sequence diagrams/SD03.uxf>) | UC11 profile editing and F06 planning are separate frames. AI recommends topics; Java schedules times. Plan and calendar updates save together. |
| SD04 | [UXF](<Sequence diagrams/SD04.uxf>) | F07 can keep a smaller valid deck. F08 requires the exact question count and constructs blanks from source text. Draft/resume and hidden keys are shown separately. |
| SD05 | [UXF](<Sequence diagrams/SD05.uxf>) | F09 grades each question with a separate strategy choice, checks exact short answers before AI, calculates marks in Java, and saves attempt/grade together. |
| SD06 | [UXF](<Sequence diagrams/SD06.uxf>) | F10 includes calendar views, manual events, saved-quiz scheduling, source-managed events, and transactional Observer updates. |
| UML-Diagram | [UXF](<UML diagrams/UML-Diagram.uxf>) | All original domain/pattern classes are retained with updated fields, methods and relationships. Adds attempts, questions, grades, source retrieval, scheduling and calendar state. |
| Use-Case-Diagram | [UXF](<Use-Case diagrams/Use-Case-Diagram.uxf>) | Keeps UC01–UC10.1, labels profile maintenance UC11 (formerly S01), and shows saved viewing, draft/resume, conditional AI grading, and the local AI provider. |

[Implementation layers: UXF](<UML diagrams/Implementation-Layers.uxf>) is an extra class diagram showing the frontend, controllers, services, repository interfaces and JDBC implementations.

## Reading the diagrams

- The class diagram has five labelled views: course/material/chat, resources, agents, Observer, and grading. A box marked `reference` names a class already shown in another view; it is not another implementation.
- Class boxes show selected members, not every constructor, getter, DTO or overload. Resource-generation overloads and some message arguments are shortened with `...`.
- The sequence diagrams show real class names. A lifeline listing alternatives (for example `SummaryService / ConceptSetService`) means the matching class for the selected feature. `AIEngine / provider` and grouped repository lifelines shorten repeated infrastructure; they are not extra Java classes.
- The Vaadin GUI calls `CourseApi`; the Java CLI sends HTTP requests directly. Both use the same authenticated API. This shared transport is condensed into the first REST message in each sequence.
- An `alt` frame shows alternative paths; a `loop` frame repeats work. Errors return through the controller and leave previously saved results intact. The summaries omit low-level exception unwinding and individual SQL statements.
- The provider is local Ollama in the checked setup; the HTTP adapter also accepts compatible hosted providers. No LangChain, vector database, separate user account store, OCR or external calendar sync is implied.
- F01/F02, profile maintenance and calendar operations are deterministic. F03/F04/F05/F07/F08 use AI with Java validation. F06 and F09 are hybrid. AI-assisted results still need human review.

## Code checked

The source is the working tree, including the uncommitted calendar work. The report source (`documentation/reports/stage2-report.html`, accompanying the PDF) and existing `stage2-f01.md` through `stage2-f10.md` were used for context; Java code takes precedence where they differ.

Key checks: `CourseService`, `MaterialService`, `SummaryService`, `ConceptSetService`, `ChatService`, `StudyAssistantFacade`, `PlanningService`, `StudyScheduler`, `PlanPersistence`, `AssessmentAgent`, `QuizGenerator`, `QuizService`, `QuizGradingService`, both grading strategies, `QuizSubmissionPersistence`, `CalendarService`, `CalendarPersistence`, and `Calendar.update`.

In particular, `StudyAssistantFacade` calls `StudyScheduler.allocate`; `PlanningAgent` does not allocate session times. `AIGradingStrategy` handles the normalized exact-match shortcut for short answers; it can return marks without calling the model. The `GradingStrategy` method returns one `QuestionGrade`, not the whole quiz result.

## Regenerate and export

```powershell
node scripts/generate-stage2-diagrams.mjs
./scripts/export-stage2-diagrams.ps1 -UmletJar 'C:/path/to/Umlet/umlet.jar'
```

Run these commands from the repository root. The generator is the source for the delivered UXF files. For changes intended to survive regeneration, edit `scripts/generate-stage2-diagrams.mjs`; direct UMLet edits are also possible, but regeneration overwrites them. The export script measures sequence frames and adjusts their coordinates to prevent overlap; it does not change their messages. It also checks for rendered UMLet syntax errors. `manifest.json` records the original file hashes so preservation can be checked.
