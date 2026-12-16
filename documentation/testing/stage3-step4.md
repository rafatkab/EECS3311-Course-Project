# Stage 3 Section 4: deterministic tests

Verified December 14, 2026. This is the technical test report section for
Section 4, **Test Deterministic Components**, of
[Stage3-Instruction.pdf](../stages/Stage3-Instruction.pdf). A Word copy is provided
as [stage3-step4-tests.docx](../reports/stage3-step4-tests.docx) for inclusion in
the final Stage 3 report. It does not replace the later official KUMA Case analyses
or the student's own conclusions about the collaboration and evidence.

## Outcome and reproduction

The final clean build executed **178 test cases in 16 suites: 178 passed,
0 failures, 0 errors, 0 skipped**. Maven completed successfully in **39.675 seconds**
using Java **17.0.12**. Twenty-one executed cases were added to the earlier
157-case suite. Five of the new cases are parameterized filename inputs rather
than five separate Java methods.

From the repository root in Windows PowerShell:

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
Push-Location backend
.\mvnw.cmd -B clean verify
Pop-Location
```

This command cleans generated build files, compiles source/tests, executes the
tests, and builds the executable JAR. `backend/target/surefire-reports/` contains
the machine-generated per-suite XML and text results. The successful Maven output
contains `Tests run: 178, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`.

The framework is JUnit Jupiter with AssertJ assertions, Spring Boot Test/MockMvc,
Mockito, real in-memory H2 repositories, and scripted loopback HTTP providers.
Tests create their own records and use fixture credentials. They do not open the
normal file-backed database or use real student data, Ollama, hosted model
credentials, KUMA generation, or Judge calls. No KUMA credits were consumed.

The base Git commit was `f3ed1ac8bd8719dff79c8e29813e2393410a9b22`, with uncommitted
project/evaluation changes. That commit alone is not the tested snapshot.
[step4-results.json](evidence/step4-results.json) records the command, per-suite
counts and test names, Java version, and SHA-256 hashes of the Step 4 changed
production/test files. Record the final committed revision in the eventual
submission report.

## Test-to-code coverage map

This is behavioral coverage, not a measured line/branch coverage percentage.
Each linked source contains the actual assertions. All counts below are executed
cases from the final Surefire reports, including parameterized invocations.

| Test suite | Cases | Main production code covered | Normal behavior, boundaries, invalid input, and error handling |
| --- | ---: | --- | --- |
| [CourseApiTests](../../backend/src/test/java/com/eecs3311/backend/course/CourseApiTests.java) | 5 | CourseController, CourseService, User, Course, JdbcCourseRepository, SecurityConfiguration | Trim/create/persist/list; blank/oversized fields; malformed/reversed dates and one-day course; authentication, CSRF, and owner isolation. |
| [MaterialApiTests](../../backend/src/test/java/com/eecs3311/backend/material/MaterialApiTests.java) | 6 | CourseController, MaterialService, MaterialParser, JdbcMaterialRepository | Upload/list/read/download real TXT/PDF/DOCX; original bytes retained; filename sanitization; bad encodings/formats, file sizes/counts; rollback of a mixed-invalid batch; ownership. |
| [MaterialParserTests](../../backend/src/test/java/com/eecs3311/backend/material/MaterialParserTests.java) | 12 | MaterialParser | UTF-8 BOM, Unicode and Windows paths; exactly 1,000,000 characters versus one more; 255-character filenames versus 256; null/blank/control-character names; 500 PDF pages versus 501; encrypted PDF; DOCX expanded-data and ZIP-entry limits. |
| [SummaryApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/SummaryApiTests.java) | 13 | SummaryService, ContentAgent, AIEngine, AiSettings, StudyResourceFactory, JdbcSummaryRepository | Saved/cached/regenerated summaries; chunk/synthesis bounds; source changes; invalid provider settings/output/evidence; one repair; timeout/rate/truncation; old-result preservation; concurrent generation and access control. |
| [ConceptApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/ConceptApiTests.java) | 13 | ConceptSetService, ContentAgent, ConceptSet, StudyResourceFactory, JdbcConceptSetRepository | Persist/cache/regenerate; normalized-name/reference deduplication; long/bullet source handling; malformed or unsupported evidence; bounded repair; provider errors; access control and concurrency. |
| [ChatApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/ChatApiTests.java) | 16 | ChatService, CourseChat, ContentAgent, CourseContextRetriever, JdbcChatRepository | Exact citation offsets and saved history; relevant follow-ups/new topics/overviews; empty/oversized questions; material limits; repair and incomplete-answer rejection; no partial history on errors; ownership, concurrency, chronological pagination. |
| [CourseContextRetrieverTests](../../backend/src/test/java/com/eecs3311/backend/ai/CourseContextRetrieverTests.java) | 4 | CourseContextRetriever, Excerpt.citation | Stable ties and six-source cap; intact Unicode surrogate pairs and exact substring offsets; missing-material failure versus unmatched-question empty result; exactly 1,000,000 aggregate characters versus one more. |
| [ChatAnswerValidatorTests](../../backend/src/test/java/com/eecs3311/backend/ai/ChatAnswerValidatorTests.java) | 2 | ChatAnswerValidator | Complete answers accepted; dangling introductions and empty list markers rejected. |
| [PlanningApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/PlanningApiTests.java) | 17 | PlanningService, PlanningAgent, StudyProfile, StudyScheduler, PlanPersistence, Calendar, PlanningRepository | Save/validate profiles; recommendation validation/diversity; future schedule allocation and observer projection; insufficient time/materials; failed regeneration preserves old plan; transaction rollback and write coordination; ownership; nonexistent DST window fails before model calls and saves no plan/study events. |
| [StudySchedulerTests](../../backend/src/test/java/com/eecs3311/backend/planning/StudySchedulerTests.java) | 10 | StudyScheduler, StudyProfile, Availability, PlanRequest | Busy intervals, exam deadline, real durations, replacement of own plan, other-course budget, weekly reset, no past sessions, invalid profile/request, DST fallback, spring-gap endpoints, next valid week, and valid windows spanning the spring transition. |
| [FlashcardApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/FlashcardApiTests.java) | 26 | FlashcardService, AssessmentAgent, FlashcardRequest, StudyResourceFactory, FlashcardRepository | Bounded batching and supported counts; selected material isolation; deduplication, source-backed answers, malformed/unfinished/unsupported cards and repair; partial usable batches; saved decks survive failures; provider errors, access control, concurrency, pagination. |
| [QuizApiTests](../../backend/src/test/java/com/eecs3311/backend/ai/QuizApiTests.java) | 18 | QuizService, QuizGenerator, QuizRequest, Quiz, QuizAttempt, QuizRepository | Count/type/difficulty limits; material selection; hidden answer keys; draft save/resume; version conflicts; required and unknown answers; submitted-attempt immutability; bounded repair; provider failures, access control, concurrency, pagination. |
| [GradingApiTests](../../backend/src/test/java/com/eecs3311/backend/assessment/GradingApiTests.java) | 18 | QuizGradingService, DeterministicGradingStrategy, AIGradingStrategy, GradeResult, GradeRepository, QuizSubmissionPersistence | Weighted totals and partial credit; exact/choice grading without a provider; normalization; invalid criteria/responses; source-backed scripted verdicts and repair; failed grading preserves draft; atomic rollback; ownership/concurrent submissions; saved weak areas feed planning. |
| [CalendarApiTests](../../backend/src/test/java/com/eecs3311/backend/planning/CalendarApiTests.java) | 14 | CalendarService, CalendarPersistence, Calendar, Course/Quiz observers, JdbcPlanningRepository | Owner-filtered reads and event persistence; overlaps versus adjacent times; invalid types/titles/ranges/course bounds; protected source-managed events; idempotent course markers; quiz schedule/update/remove; observer rollback; deadline constraints. |
| [EvalTraceTests](../../backend/src/test/java/com/eecs3311/backend/evaluation/EvalTraceTests.java) | 3 | EvalTrace and model-observation lifecycle | Fresh authorization lease per Input; ordinary application calls do not export; rejected export yields false; missing capture settings allow subsequent Inputs. Uses a loopback OTLP fixture. |
| [BackendApplicationTests](../../backend/src/test/java/com/eecs3311/backend/BackendApplicationTests.java) | 1 | BackendApplication, Spring configuration, actuator health | Application context starts and the real health endpoint reports UP. |
| **Total** | **178** | **16 suites** | **All passed; no skipped cases.** |

### Concrete integration checks

These exercise interacting components rather than only testing individual methods:

- `MaterialApiTests.rollsBackWholeRequestWhenAnyFileIsInvalid` submits one valid
  file plus an invalid PDF through the controller and asserts that no material
  rows survive the transaction.
- `GradingApiTests.mixedStrategiesCalculateWeightedScoresAndPartialCredit`
  checks a mixed quiz against scripted verdicts and verifies **3 earned points
  out of 5, 60%**, per-question methods, feedback, and token accounting.
- `GradingApiTests.persistenceFailureRollsBackFinishedStateAndGradeTogether`
  injects a repository failure and verifies the attempt and grade remain consistent.
- `PlanningApiTests.observerFailureRollsBackBothThePlanAndItsCalendarProjection`
  verifies atomic persistence of the plan and its observer-generated calendar.
- `CalendarApiTests.observerFailureRollsBackQuizSourceAndKeepsPreviousEvent`
  checks the stored quiz schedule and calendar event after a projection failure.
- The new DST API regression verifies HTTP validation, scheduler prechecks, zero
  provider calls, and absence of saved plans/study events together.

The AI-named suites supply fixed HTTP responses and errors. Passing them proves
the application's deterministic parsing, validation, retries, and persistence
behavior for those responses, not that a live model will always answer correctly.

## Important defect found and fixed: DST-01

**Problem.** A saved weekly availability can land on a nonexistent local time on
the spring daylight-saving transition. `LocalDateTime.atZone` silently shifted
such an endpoint forward. In Toronto on March 14, 2027, a student window of
`02:00–02:30` was treated as `03:00–03:30`. A schedule could therefore be saved
outside the student's requested wall-clock availability.

**Before-fix evidence.** The 157 existing tests passed. After adding the boundary
tests, the focused run executed 43 cases and produced four assertion failures,
with zero test errors or skips:

| Regression | Observed before correction |
| --- | --- |
| nonexistentSpringForwardAvailabilityMustNotBecomeAnUnrequestedLaterSlot | The scheduler returned a slot instead of rejecting unavailable time. |
| skipsAGapWindowAndUsesTheNextValidWeek | Returned `2027-03-14T07:00:00Z`; expected the next real occurrence, `2027-03-21T06:00:00Z`. |
| anAvailabilityEndpointInsideTheGapMustNotExtendTheWindow | A nonexistent end boundary enlarged the usable interval instead of failing. |
| nonexistentDstAvailabilityFailsBeforeModelCallsAndPersistsNoPlanOrStudyEvents | The API returned HTTP 200 when insufficient valid time should have produced HTTP 400. |

The exact failed test names and assertion messages are preserved in
[step4-before-fix.json](evidence/step4-before-fix.json), not discarded after the fix.

**Correction.** [StudyScheduler.java](../../backend/src/main/java/com/eecs3311/backend/planning/StudyScheduler.java)
now checks the zone's valid offsets for both dated availability endpoints before
converting them to Instants. If either endpoint is in a spring-forward gap, that
window occurrence is skipped. The weekly rule remains available on other dates.
This deliberately skips the entire affected occurrence, including a window with
only one nonexistent endpoint; it does not silently shift or partially reinterpret
the student's boundaries. A student may supply another valid window or extend
the planning dates.

**After-fix evidence.** All 43 focused tests passed. The next valid week is used
when allowed, and valid `01:30–03:30` availability still supports two 30-minute
sessions across the jump using elapsed time. Existing fall-back-duration tests
also pass. The API regression asserts HTTP 400, zero provider calls, and zero
saved plan/study-event rows when no real slot exists. The final clean full build
then passed all 178 cases.

## Evidence and limits

Public, selected evidence is saved alongside this report section:

- [step4-results.json](evidence/step4-results.json): full run summary, counts,
  exact test inventory, source links, and changed-file hashes.
- [step4-before-fix.json](evidence/step4-before-fix.json): the four confirmed
  failures before the implementation correction.
- [step4-after-fix.json](evidence/step4-after-fix.json): passing focused regression.

Raw local logs remain ignored by Git under `course-demo/results/step4/`:
`baseline-tests.log`, `regression-before-fix.log`, `regression-after-fix.log`, and
`final-clean-verify.log`. Surefire XML reports are generated under ignored
`backend/target/`. The public summaries omit JVM system properties and complete
test logs; they are evidence summaries, not substituted Judge reports.

The test map covers important backend deterministic behavior across F01–F10 and
the new trace integration. It is not exhaustive proof of all code paths. No line
or branch coverage percentage was measured. These tests do not evaluate Vaadin
browser layout, arbitrary live-model reasoning, performance under production
load, all possible interleavings, or hosted KUMA outcomes. Scheduler unit tests
use explicit dates/Instants; some existing planning API tests derive a future
week from the current date and use fixtures ending in 2035.

Section 4's tests, clean execution, coverage explanation, and defect evidence are
prepared. Include the Word section in the final `stage3-report`, with the final
commit and the student's reviewed conclusions. The later ten official KUMA Cases
and individual Case analyses are separate assignment requirements.
