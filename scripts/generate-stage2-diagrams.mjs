// Native UMLet sources for the Stage 2 implementation. No external packages needed.
// Run from any directory: node scripts/generate-stage2-diagrams.mjs
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const diagrams = path.join(root, 'documentation', 'diagrams');
const output = path.join(diagrams, 'stage2');
const xml = s => String(s).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');
const artifacts = [];
function element(id, x, y, w, h, text, points = '') {
  return { id, x, y, w, h, text, points };
}
function save(relative, elements, original, description) {
  for (const e of elements) {
    if (![e.x, e.y, e.w, e.h].every(Number.isFinite) || e.w < 1 || e.h < 1) throw Error(`Bad bounds: ${relative}`);
  }
  const body = elements.map(e => `  <element>\n    <id>${e.id}</id>\n    <coordinates><x>${e.x}</x><y>${e.y}</y><w>${e.w}</w><h>${e.h}</h></coordinates>\n    <panel_attributes>${xml(e.text)}</panel_attributes>\n    <additional_attributes>${xml(e.points)}</additional_attributes>\n  </element>`).join('\n');
  const target = path.join(output, relative);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, `<?xml version="1.0" encoding="UTF-8"?>\n<diagram program="umlet" version="15.1">\n  <zoom_level>10</zoom_level>\n${body}\n</diagram>\n`);
  artifacts.push({ file: relative.replaceAll('\\', '/'), original, description,
    originalSha256: original ? crypto.createHash('sha256').update(fs.readFileSync(path.join(diagrams, original))).digest('hex') : null });
}
function sequence(title, objects, lines) {
  // UMLet reserves semicolons for message properties, not prose punctuation.
  return { title, objects, lines: lines.trim().split('\n').map(s => s.trim())
    .filter(Boolean).map(s => s.startsWith('combinedFragment=') || s.startsWith('..=') ? s : s.replaceAll(';', ','))
    .map(s => s.replace(/^(\w+)->\1\s*:/, '$1->$1 + :')) };
}
function saveSequences(number, title, frames) {
  let y = 20;
  const els = [];
  for (const f of frames) {
    const h = Math.max(550, (f.lines.length + 6) * 32);
    const text = [`title=${f.title}`, 'autoTick=true', ...f.objects.map(([alias, label]) => `obj=${label.replace(/ ACTOR$/, '')}~${alias}`), '', ...f.lines].join('\n');
    els.push(element('UMLSequenceAllInOne', 20, y, 3000, h, text));
    y += h + 80;
  }
  save(`Sequence diagrams/${number}.uxf`, els, `Sequence diagrams/${number}.uxf`, title);
}

saveSequences('SD01', 'F01 course creation and F02 material upload', [
  sequence('SD01 A - Create course (F01 / UC01, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'MainView / CLI'], ['api', 'CourseController'], ['svc', 'CourseService'],
    ['user', 'User'], ['course', 'Course'], ['repo', 'CourseRepository'], ['cal', 'Calendar'], ['db', 'PlanningRepository']
  ], `
    s->ui : Enter course name, description and dates
    ui->api : createCourse(request), authenticated REST + CSRF
    api->svc : createCourse(username, request)
    svc->user : authenticated(username).createCourse(...)
    user->course : new Course(...), validate fields and date order
    combinedFragment=alt~create s db; course:[Invalid fields]
    course.>api : Validation error via service / ApiExceptionHandler
    api.>ui : Error; keep form input
    ..=create; course:[Valid course]
    svc:[Begin transaction; acquire owner's PlanningLock]
    svc->repo : save(course), JDBC / H2
    svc->course : attach(calendar); notifyObservers()
    course->cal : update(course)
    cal->db : replaceCourseDates(course, profile zone or UTC)
    svc->course : detach(calendar), also on failure
    svc:[Commit course and date markers together; rollback both on error]
    svc.>api : Saved Course
    api.>ui : Created course
    ui->api : viewCourses()
    api->svc : viewCourses(username)
    svc->user : viewCourses(repository)
    user->repo : findByOwner(userId)
    repo.>ui : Owned courses via User, service and controller
    ui.>s : Show updated dashboard / CLI result
    --=create
  `),
  sequence('SD01 B - Upload materials (F02 / UC02, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'CourseMaterialsPanel / CLI'], ['api', 'CourseController'], ['svc', 'MaterialService'],
    ['owner', 'CourseService'], ['parser', 'MaterialParser'], ['course', 'Course'], ['repo', 'MaterialRepository']
  ], `
    s->ui : Select course and PDF / DOCX / TXT files
    ui->api : uploadMaterial(courseId, files), REST + CSRF
    api->svc : uploadMaterial(username, courseId, files)
    svc->owner : getCourse(username, courseId), ownership
    owner.>svc : Owned Course or 404
    svc:[Transactional API batch; GUI sends each file independently]
    combinedFragment=loop [Each uploaded file]~files s repo
    svc->parser : parse(fileName, bytes)
    parser->parser : Check size, format, integrity and readable text
    combinedFragment=alt~parse s repo; parser:[Unsupported / oversized / unreadable]
    parser.>svc : Validation error; no OCR
    svc.>ui : Roll back this API batch; explain error
    ..=parse; parser:[Valid file]
    parser.>svc : Normalized file metadata and extracted text
    svc->course : addMaterial(fileName, fileType, size, text)
    course.>svc : New LearningMaterial
    svc->repo : save(material, original bytes), JDBC / H2
    --=parse
    --=files
    svc.>ui : Saved materials via controller
    ui->api : listMaterials / materialContent / downloadMaterial
    api->svc : listMaterials / getMaterial / download
    svc->repo : Read metadata, text or original bytes after ownership check
    repo.>ui : Saved content via service and controller
    ui.>s : List materials, preview text or download original
  `)
]);

saveSequences('SD02', 'F03 summaries, F04 concepts and F05 course questions', [
  sequence('SD02 A - Summary or concepts (F03 / UC03 and F04 / UC04, AI-based)', [
    ['s', 'Student ACTOR'], ['ui', 'SummaryActions / ConceptActions / CLI'], ['api', 'SummaryController / ConceptSetController'],
    ['svc', 'SummaryService / ConceptSetService'], ['course', 'Course'], ['facade', 'StudyAssistantFacade'],
    ['agent', 'ContentAgent'], ['engine', 'AIEngine singleton'], ['llm', 'Ollama / compatible provider'],
    ['factory', 'StudyResourceFactory'], ['repo', 'SummaryRepository / ConceptSetRepository']
  ], `
    s->ui : Generate or regenerate summary / concepts
    ui->api : summarize / extractConcepts, REST + CSRF for generation
    api->svc : summarize(...) / extractConcepts(...), regenerate flag
    svc:[Check course/material ownership; generation lock; hash getContent()]
    svc->repo : find(courseId, materialId)
    combinedFragment=alt~resource s repo; svc:[Matching saved result and no regeneration]
    repo.>ui : Saved Summary / ConceptSet via service and controller
    ..=resource; svc:[Generate or replace]
    svc->course : generateStudyResource(material or ConceptSet type)
    course->facade : summarize(material) / extractConcepts(material)
    facade->agent : summarize(material) / extractConcepts(material)
    agent:[Read LearningMaterial.getContent(); plan source sections]
    combinedFragment=loop [Sections, optional synthesis and at most one repair per output]~sections agent llm
    agent->engine : generate(context, instruction, settings, timeout, schema)
    engine->llm : HTTP request, bounded concurrency and timeout
    llm.>engine : Structured response or provider error
    engine.>agent : Completion with content and reported token usage
    agent->agent : Validate structure and source IDs; resolve exact quotations
    --=sections
    combinedFragment=alt~valid s repo; agent:[Validated draft]
    agent.>facade : Draft / ConceptDraft, not a saved domain resource
    facade->factory : createResource(type, material, draft)
    factory.>svc : Summary / ConceptSet via Facade and Course
    svc->repo : save(resource), only after generation succeeds
    svc.>ui : Saved resource via controller
    ui.>s : Show summary or concepts with source quotations
    ..=valid; agent:[Invalid output, insufficient text or provider failure]
    agent.>ui : Error via facade, course, service and controller
    ui.>s : Explain failure; previous saved result remains unchanged
    --=valid
    --=resource
    svc:[Release generation lock; no database transaction spans model calls]
    s->ui : View saved summary / concepts
    ui->api : getSummary / getConceptSet, authenticated GET
    api->svc : getSummary(...) / getConceptSet(...)
    svc->repo : find(courseId, materialId), verify ownership and source hash
    repo.>ui : Saved resource via service / controller, no model call
  `),
  sequence('SD02 B - Course questions (F05 / UC05, AI-based)', [
    ['s', 'Student ACTOR'], ['ui', 'CourseChatPanel / CLI'], ['api', 'ChatController'], ['svc', 'ChatService'],
    ['course', 'Course'], ['chat', 'CourseChat'], ['facade', 'StudyAssistantFacade'], ['agent', 'ContentAgent'],
    ['retriever', 'CourseContextRetriever'], ['engine', 'AIEngine / provider'], ['repo', 'ChatRepository']
  ], `
    s->ui : Send a course question or follow-up
    ui->api : askQuestion(courseId, question), REST + CSRF
    api->svc : askQuestion(username, courseId, question)
    svc:[Check ownership, question/context limits and generation lock]
    svc->repo : history(courseId, null)
    repo.>svc : Recent ChatTurn records
    svc->chat : new CourseChat(course, history)
    svc->course : askQuestion(question, chat, materials, assistant)
    course->chat : askQuestion(question, materials, assistant)
    chat->facade : answerQuestion(course, question, materials, history)
    facade->agent : answerQuestion(...)
    agent->retriever : isFollowUp / retrieve(materials, question, recent)
    retriever.>agent : Ranked excerpts; overview searches across materials
    combinedFragment=alt~answer s repo; agent:[Specific question has no matching passages]
    agent.>svc : Insufficient-context AnswerDraft without a model call
    ..=answer; agent:[Source context available]
    agent->engine : generate(source excerpts, question and response schema)
    engine.>agent : Structured answer and source IDs
    agent->agent : Validate citations and completeness; one repair if needed
    agent.>svc : Validated AnswerDraft through facade, chat and course
    --=answer
    combinedFragment=alt~saved s repo; svc:[Valid answer or insufficient-context response]
    svc->repo : save(new ChatTurn(...))
    repo.>ui : Saved answer and source quotations via service / controller
    ui.>s : Display answer; expand sources; load older history if needed
    ..=saved; svc:[Provider failure or invalid output after repair]
    svc.>ui : Error; history unchanged; retain question input
    --=saved
  `)
]);

saveSequences('SD03', 'F06 study planning and UC11 study profile', [
  sequence('SD03 A - Maintain study profile (UC11, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'StudyPlanningPanel / CLI'], ['api', 'PlanningController'],
    ['svc', 'PlanningService'], ['profile', 'StudyProfile'], ['repo', 'PlanningRepository']
  ], `
    s->ui : Edit weekly minutes, availability, zone, preferences and habits
    ui->api : saveProfile(input), authenticated PUT + CSRF
    api->svc : saveProfile(username, new StudyProfile(...))
    svc->repo : profile(owner), under owner's PlanningLock
    svc->profile : updateAvailability(...).updatePreferences(...)
    profile->profile : Validate windows, minute budget and time zone
    combinedFragment=alt~profile s repo; profile:[Valid profile]
    svc->repo : saveProfile(updated)
    svc.>ui : Saved StudyProfile via controller
    ui.>s : Show saved values; existing plans stay unchanged
    ..=profile; profile:[Invalid input]
    profile.>ui : Error via service / controller; keep form input
    --=profile
  `),
  sequence('SD03 B - Generate study plan (F06 / UC06, hybrid)', [
    ['s', 'Student ACTOR'], ['ui', 'StudyPlanningPanel / CLI'], ['api', 'PlanningController'], ['svc', 'PlanningService'],
    ['course', 'Course'], ['facade', 'StudyAssistantFacade'], ['agent', 'PlanningAgent'], ['engine', 'AIEngine / provider'],
    ['scheduler', 'StudyScheduler'], ['factory', 'StudyResourceFactory'], ['store', 'PlanPersistence'],
    ['plan', 'StudyPlan'], ['cal', 'Calendar'], ['repo', 'PlanningRepository']
  ], `
    s->ui : Choose course, plan dates, session count and duration
    ui->api : generate(courseId, PlanRequest), REST + CSRF
    api->svc : generate(username, courseId, request)
    svc:[Verify ownership; acquire owner lock; require saved profile]
    svc->repo : profile(owner); read course materials through MaterialRepository
    svc->cal : planningEvents(profile, request)
    cal->repo : events(owner, calendar-week range)
    svc->scheduler : allocate(...) preflight: time budget, deadlines and conflicts
    combinedFragment=alt~planning s repo; svc:[Valid request and enough study time]
    svc->course : generateStudyResource(profile, calendar, request, materials, assistant)
    course->facade : generateStudyPlan(...)
    facade->cal : planningEvents(profile, request)
    facade->agent : generateStudyPlan(course, profile, request, materials, events)
    agent:[Retrieve source passages and latest saved quiz grades / weak areas]
    agent->engine : Request topic priorities and study activities, not start times
    engine.>agent : Recommendations; validate citations and completed tasks
    agent.>facade : Validated PlanningAgent.Draft; one repair per output if needed
    facade->scheduler : allocate(courseId, profile, request, events, now)
    scheduler.>facade : Java-selected conflict-free session starts
    facade->factory : createResource(StudyPlan, course, draft, profile, request, starts)
    factory->plan : new StudyPlan with StudySession objects
    plan.>svc : Plan via factory, facade and course
    svc->store : save(plan, calendar)
    store:[Begin transaction]
    store->repo : savePlan(plan)
    store->plan : attach(calendar); notifyObservers()
    plan->cal : update(plan)
    cal->repo : replaceStudySessions(owner, plan)
    store->plan : detach(calendar), also on failure
    store:[Commit plan and sessions together; rollback both on failure]
    store.>ui : Saved plan via service / controller
    ui.>s : Show priorities, sessions and source quotations
    ..=planning; svc:[Bad input, no time, invalid output or provider failure]
    svc.>ui : Error; old plan and calendar remain unchanged
    --=planning
  `)
]);

saveSequences('SD04', 'F07 flashcards and F08 quiz generation / attempts', [
  sequence('SD04 A - Flashcards (F07 / UC07, AI-based)', [
    ['s', 'Student ACTOR'], ['ui', 'FlashcardPanel / CLI'], ['api', 'FlashcardController'], ['svc', 'FlashcardService'],
    ['course', 'Course'], ['facade', 'StudyAssistantFacade'], ['agent', 'AssessmentAgent'], ['engine', 'AIEngine / provider'],
    ['factory', 'StudyResourceFactory'], ['repo', 'FlashcardRepository']
  ], `
    s->ui : Choose materials, maximum card count and optional topic
    ui->api : generate(courseId, FlashcardRequest), REST + CSRF
    api->svc : generate(username, courseId, request)
    svc:[Check ownership and material limits; acquire generation lock]
    svc->course : generateStudyResource(request, materials, assistant)
    course->facade : generateFlashcards(course, request, materials)
    facade->agent : generateFlashcards(...)
    combinedFragment=loop [Unused facts within shared call / time budget]~cards agent engine
    agent->engine : Generate a small batch; retry invalid batches as single cards
    engine.>agent : Questions, source answers and excerpt IDs
    agent->agent : Validate source answers; remove duplicates; one repair per batch
    agent:[Keep valid cards, skip unusable facts, continue toward the maximum]
    --=cards
    combinedFragment=alt~deck s repo; agent:[At least one valid card]
    agent.>facade : FlashcardDraft, possibly smaller than requested maximum
    facade->factory : createResource(FlashcardDeck, course, draft, request)
    factory.>svc : FlashcardDeck via facade and course
    svc->repo : save(deck), complete saved snapshot
    svc.>ui : Saved deck via controller, with smaller-deck notice if needed
    ui.>s : Show questions; reveal answers and sources; navigate cards
    ..=deck; agent:[No valid cards / unrecovered provider failure]
    svc.>ui : Error; earlier decks unchanged
    --=deck
    s->ui : Reopen a saved deck
    ui->api : get(courseId, deckId)
    api->svc : get(username, courseId, deckId)
    svc->repo : find(courseId, deckId), after ownership check
    repo.>ui : Saved cards through service / controller; no model call
  `),
  sequence('SD04 B - Quiz generation (F08 / UC08, AI-based)', [
    ['s', 'Student ACTOR'], ['ui', 'QuizPanel / CLI'], ['api', 'QuizController'], ['svc', 'QuizService'], ['course', 'Course'],
    ['facade', 'StudyAssistantFacade'], ['agent', 'AssessmentAgent'], ['generator', 'QuizGenerator'],
    ['engine', 'AIEngine / provider'], ['factory', 'StudyResourceFactory'], ['repo', 'QuizRepository']
  ], `
    s->ui : Choose count, difficulty, topics, types and materials
    ui->api : generate(courseId, QuizRequest), REST + CSRF
    api->svc : generate(username, courseId, request)
    svc:[Check ownership, source limits and generation lock]
    svc->course : generateStudyResource(request, materials, assistant)
    course->facade : generateQuiz(course, request, materials)
    facade->agent : generateQuiz(course, request, materials)
    agent->generator : generate(course, request, materials)
    combinedFragment=loop [Source facts within call / time budget]~quiz generator engine
    generator->engine : Select a source phrase and optional MCQ distractors
    engine.>generator : Structured phrase selection and distractors
    generator->generator : Build source blank; key must restore original sentence
    generator->generator : Validate choices, sources and uniqueness; one repair per fact
    generator:[Skip unusable facts and continue; shuffle valid MCQ choices]
    --=quiz
    combinedFragment=alt~count s repo; generator:[Exact requested count validates]
    generator.>facade : QuizGenerator.Draft via AssessmentAgent
    facade->factory : createResource(Quiz, course, draft, request)
    factory.>svc : Quiz via facade and course
    svc->repo : save(quiz), including private keys and source quotations
    svc.>ui : quiz.startQuiz() via controller, answer keys hidden
    ui.>s : Show public questions and saved quiz
    ..=count; generator:[Short / invalid result or provider failure]
    svc.>ui : Error; no incomplete quiz saved; earlier quizzes unchanged
    --=count
  `),
  sequence('SD04 C - Save and resume a quiz attempt (F08 / UC09, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'QuizPanel / CLI'], ['api', 'QuizController'], ['svc', 'QuizService'], ['repo', 'QuizRepository']
  ], `
    s->ui : Start a saved quiz
    ui->api : start(course, quiz), REST + CSRF
    api->svc : start(username, course, quiz)
    svc->repo : find(course, quiz); createAttempt(quizId), ownership checked
    repo.>ui : QuizAttempt.View via service / controller; keys hidden
    s->ui : Enter answers; Save draft
    ui->api : save(course, quiz, attempt, responses and version)
    api->svc : save(..., submit=false)
    svc:[Validate ownership, response IDs/types and expected version; lock attempt]
    combinedFragment=alt~draft s repo; svc:[Draft is valid and current]
    svc->repo : update(attempt), optimistic version check
    repo.>ui : Saved draft via service / controller
    s->ui : Reopen attempt
    ui->api : attempt(course, quiz, attemptId)
    api->svc : attempt(username, course, quiz, attemptId)
    svc->repo : Read saved responses and version
    repo.>ui : Resume draft; answer keys remain hidden
    ..=draft; svc:[Stale version / invalid answer / finished attempt]
    svc.>ui : Error; saved responses unchanged
    --=draft
    s:[Finish and grade follows SD05; a retake creates a new QuizAttempt]
  `)
]);

saveSequences('SD05', 'F09 quiz submission and per-question grading', [
  sequence('SD05 - Submit and grade quiz (F09 / UC09, hybrid)', [
    ['s', 'Student ACTOR'], ['ui', 'QuizPanel / CLI'], ['api', 'QuizController'], ['svc', 'QuizService'], ['quiz', 'Quiz'],
    ['grading', 'QuizGradingService (new context)'], ['rule', 'DeterministicGradingStrategy'], ['ai', 'AIGradingStrategy'],
    ['engine', 'AIEngine / provider'], ['store', 'QuizSubmissionPersistence'], ['repo', 'QuizRepository / GradeRepository']
  ], `
    s->ui : Finish attempt, or grade an older finished attempt
    ui->api : submit / grade, responses and expected version, REST + CSRF
    api->svc : save(..., submit=true) / gradeSaved(...)
    svc:[Check ownership, attempt lock, version, response IDs and completeness]
    combinedFragment=alt~cached s repo; svc:[Older finished attempt already has a grade]
    svc->repo : grades.find(quizId, attemptId)
    repo.>ui : Cached GradeResult via service / controller; no model call
    ..=cached; svc:[New grade required]
    svc->quiz : submitQuiz(attempt, grading.getObject())
    quiz->grading : gradeQuiz(quiz, attempt)
    grading:[Validate all stored keys, points and source criteria before AI calls]
    combinedFragment=loop [Each question]~questions grading engine
    combinedFragment=alt~strategy grading engine; grading:[Multiple choice]
    grading->grading : setStrategy(deterministic)
    grading->rule : grade(question, response, budget)
    rule.>grading : Full / zero points and feedback from saved key
    ..=strategy; grading:[Short answer]
    grading->grading : setStrategy(ai)
    grading->ai : grade(question, response, budget)
    combinedFragment=alt~literal grading engine; ai:[Normalized response matches key]
    ai.>grading : Full points, EXACT_MATCH; no model call
    ..=literal; ai:[Semantic evaluation needed]
    ai->engine : Source, saved key, rubric and untrusted response
    engine.>ai : CORRECT / PARTIAL / INCORRECT and reason code
    ai->ai : Validate verdict; at most one repair
    ai->ai : Java assigns full / half / zero points and builds feedback
    ai.>grading : QuestionGrade, or error after failed repair / provider failure
    --=literal
    --=strategy
    --=questions
    combinedFragment=alt~outcome s repo; grading:[All question grades valid]
    grading.>quiz : GradeResult with Java-calculated weighted totals and weak areas
    quiz.>svc : GradeResult
    combinedFragment=alt~persist svc repo; svc:[New submission]
    svc->store : submit(finishedAttempt, result)
    store->repo : Version-checked attempt update and grade save in one transaction
    ..=persist; svc:[Older finished attempt without grade]
    svc->repo : GradeRepository.save(result); keep finished responses
    --=persist
    svc.>ui : Saved score, feedback, source review and weak areas
    ui.>s : Display results; next plan can use saved weaknesses
    ..=outcome; grading:[Invalid criteria, provider failure or storage error]
    svc.>ui : Error; no partial grade; saved attempt unchanged / transaction rolled back
    ui.>s : Preserve form answers for Save draft or retry
    --=outcome
    --=cached
  `)
]);

saveSequences('SD06', 'F10 calendar views, manual events and quiz scheduling', [
  sequence('SD06 A - View calendar (F10 / UC10, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'CalendarPanel / CLI'], ['api', 'CalendarController'], ['svc', 'CalendarService'],
    ['store', 'CalendarPersistence'], ['course', 'Course'], ['cal', 'Calendar'], ['repo', 'PlanningRepository']
  ], `
    s->ui : Open month / week / agenda; choose range and course filter
    ui->api : view(from, to, optional course), authenticated GET
    api->svc : view(username, from, to, course)
    svc:[Validate range and ownership; acquire owner lock]
    svc->store : snapshot(owner, ownedCourses, from, to)
    store:[Transaction: backfill / refresh course markers without duplicates]
    combinedFragment=loop [Owned courses]~dates store repo
    store->course : attach(calendar); notifyObservers()
    course->cal : update(course)
    cal->repo : replaceCourseDates(course, profile zone or UTC)
    store->course : detach(calendar)
    --=dates
    store->cal : viewEvents(from, to)
    cal->repo : events(owner, from, to)
    repo.>svc : Owned date markers, commitments and sessions via Calendar / persistence
    svc->svc : Apply optional course filter
    svc.>ui : State(zoneId, courses, events) via controller
    ui.>s : Show calendar; saved viewing makes no model calls
  `),
  sequence('SD06 B - Add, remove or schedule events (F10 / UC10.1, deterministic)', [
    ['s', 'Student ACTOR'], ['ui', 'CalendarPanel / CLI'], ['api', 'CalendarController'], ['svc', 'CalendarService'],
    ['store', 'CalendarPersistence'], ['quiz', 'Quiz'], ['cal', 'Calendar'], ['repo', 'PlanningRepository / QuizRepository']
  ], `
    s->ui : Add manual event or schedule / reschedule saved quiz
    ui->api : add(Input), authenticated POST + CSRF
    api->svc : add(username, input)
    svc:[Check ownership; lock owner; validate type, title, dates, duration and conflicts]
    combinedFragment=alt~add s repo; svc:[Manual academic or busy event]
    svc->cal : addEvent(new CalendarEvent(...))
    cal->repo : addEvent(event)
    ..=add; svc:[Saved quiz selected]
    svc->repo : QuizRepository.find(courseId, quizId)
    svc->store : saveQuiz(quiz, schedule, owner)
    store:[Begin transaction]
    store->repo : saveQuizSchedule(schedule)
    store->quiz : schedule(details); attach(calendar); notifyObservers()
    quiz->cal : update(quiz)
    cal->repo : replaceQuizEvent(owner, quiz)
    store->quiz : detach(calendar)
    store:[Commit schedule and event together; rollback both on error]
    --=add
    svc.>ui : Saved event via controller, or validation error
    ui.>s : Refresh calendar; retain form inputs on failure
    s->ui : Remove event
    ui->api : remove(eventId), DELETE + CSRF
    api->svc : remove(username, eventId)
    svc->repo : Read owned event and verify course ownership
    combinedFragment=alt~remove s repo; svc:[Manual event]
    svc->cal : removeEvent(courseId, eventId)
    cal->repo : removeManualEvent(owner, courseId, eventId)
    ..=remove; svc:[Linked saved quiz]
    svc->store : saveQuiz(quiz, null, owner)
    store->repo : removeQuizSchedule(owner, quizId)
    store->quiz : schedule(null); attach(calendar); notifyObservers()
    quiz->cal : update(quiz)
    cal->repo : replaceQuizEvent(owner, quiz), remove quiz event
    store->quiz : detach(calendar); commit schedule and event removal together
    ..=remove; svc:[Course marker or generated study session]
    svc.>ui : Reject direct removal; explain source-managed event
    --=remove
    ui.>s : Updated calendar; unscheduling keeps the quiz and attempts
    svc:[Markers do not block time. New commitments can overlap old study sessions.]
    svc:[Flag overlaps; regenerate F06 plan to move sessions. No model call here.]
  `)
]);

// Diagram helpers. Each panel is a separate view; reference boxes name the same class.
function packageBox(x, y, w, h, title) { return element('UMLPackage', x, y, w, h, title + '\n--'); }
function klass(x, y, w, h, text) { return element('UMLClass', x, y, w, h, text); }
function note(x, y, w, h, text) { return element('UMLNote', x, y, w, h, text); }
function relation(points, type = '->', label = '') {
  // UMLet uses repeated '<' characters rather than PlantUML's '|>' notation.
  if (type === '-|>' || type === '.|>') {
    points = points.slice().reverse();
    type = type === '-|>' ? '<<-' : '<<.';
  } else if (type === '<<-') {
    type = '<<<<<-'; // Filled composition diamond at the owning end.
  }
  const xs = points.map(p => p[0]), ys = points.map(p => p[1]);
  const x = Math.min(...xs) - 10, y = Math.min(...ys) - 10;
  return element('Relation', x, y, Math.max(...xs) - x + 10, Math.max(...ys) - y + 10,
    `lt=${type}${label ? '\n' + label : ''}`, points.flatMap(p => [p[0] - x, p[1] - y]).join(';'));
}
const classes = [];
const add = (...els) => classes.push(...els);
add(packageBox(20, 20, 1900, 690, 'A. Course, materials and chat - implemented domain'));
add(klass(70, 100, 330, 170, '<<record>>\nUser\n--\nuserId: UUID; name: String\n--\n+authenticated(username): User\n+createCourse(...): Course\n+viewCourses(repository): List<Course>'));
add(klass(580, 100, 560, 230, 'Course\n--\n-courseId, ownerId: UUID\n-name, description: String\n-startDate, endDate: LocalDate\n-createdAt: Instant\n--\n+addMaterial(...): LearningMaterial\n+generateStudyResource(...): StudyResource\n+askQuestion(...): ContentAgent.AnswerDraft\n+attach / detach / notifyObservers()'));
add(klass(1390, 100, 470, 190, '<<record>>\nLearningMaterial\n--\nmaterialId, courseId: UUID\nfileName, fileType: String; sizeBytes: long\nuploadDate: Instant; content: String\n--\n+getContent(): String'));
add(klass(580, 450, 560, 150, '<<record>>\nCourseChat\n--\ncourse: Course; history: List<ChatTurn>\n--\n+askQuestion(...): ContentAgent.AnswerDraft\n+viewHistory(): List<ChatTurn>'));
add(klass(1390, 450, 470, 170, '<<record>>\nChatTurn\n--\nturnId, courseId: UUID; sequence: long\nquestion, answer: String; answerable: boolean\ncitations: List<Citation>; model: String\nmodelCalls, inputTokens, outputTokens'));
add(note(70, 450, 360, 170, 'User has no email field or in-memory\ncourse collection. Ownership comes\nfrom the authenticated username.\nCourses/materials/chat are stored\nthrough repositories, not in the UI.'));
add(relation([[400, 180], [580, 180]], '->', 'createCourse'));
add(relation([[1140, 180], [1390, 180]], '->', 'addMaterial'));
add(relation([[800, 330], [800, 450]], '->', 'askQuestion'));
add(relation([[1140, 520], [1390, 520]], '->', 'history snapshot'));

add(packageBox(20, 760, 1900, 830, 'B. Generated resources - inheritance and owned data'));
add(klass(660, 830, 620, 170, '/StudyResource/\n--\n-resourceId, courseId, materialId: UUID\n-createdAt: Instant\n--\n+getResourceId / getCourseId / getMaterialId / getCreatedAt\n/view(): String/'));
const productXs = [60, 430, 800, 1170, 1540];
const productText = [
  'Summary\n--\n-summaryText: String\n-evidence: List<String>\n-sourceHash: String\n-model; usage counters\n--\n+view(): String',
  'ConceptSet\n--\n-concepts: List<Concept>\n-sourceHash: String\n-model; usage counters\n--\n+getConcepts(): List<Concept>\n+view(): String',
  'StudyPlan\n--\n-request: PlanRequest\n-profile: StudyProfile\n-priorityTopics: List<StudyTopic>\n-sessions: List<StudySession>\n--\n+getSessions(): List<StudySession>\n+attach / detach / notifyObservers()\n+view(): String',
  'FlashcardDeck\n--\n-request: FlashcardRequest\n-cards: List<Flashcard>\n-model; usage counters\n--\n+viewCards(): List<Flashcard>\n+view(): String',
  'Quiz\n--\n-request: QuizRequest\n-questions: List<QuizQuestion>\n-schedule: QuizSchedule\n--\n+startQuiz(): Quiz.View\n+submitQuiz(attempt, service): GradeResult\n+schedule / getSchedule\n+attach / detach / notifyObservers()'
];
productXs.forEach((x, i) => {
  add(klass(x, 1100, 330, 250, productText[i]));
  add(relation([[x + 165, 1100], [x + 165, 1040], [970, 1040], [970, 1000]], '-|>'));
});
add(klass(800, 1440, 330, 100, '<<record>>\nStudySession\n--\ntopic, activityType, instructions\nstartTime: Instant; duration: int\n+endTime(): Instant'));
add(klass(1170, 1440, 330, 100, '<<record>>\nFlashcard\n--\nquestion, answer, citations'));
add(klass(1540, 1440, 330, 100, '<<record>>\nQuizQuestion\n--\nquestion, type, choices, expectedAnswer\npoints, citations; +publicView()'));
add(relation([[965, 1350], [965, 1440]], '<<-', 'sessions 1..*'));
add(relation([[1335, 1350], [1335, 1440]], '<<-', 'cards 1..*'));
add(relation([[1705, 1350], [1705, 1440]], '<<-', 'questions 1..*'));
add(note(60, 1440, 640, 100, 'Each resource belongs to a course. materialId is optional for\ncourse-wide plans, decks and quizzes; selected source IDs live\nin requests/citations. Additional evidence and usage fields are\nomitted from some boxes for readability.'));

add(packageBox(20, 1640, 1900, 970, 'C. Agents, Facade, Singleton and Simple Factory'));
add(klass(70, 1720, 490, 230, '<<Facade>>\nStudyAssistantFacade\n--\n+summarize(material): Summary\n+extractConcepts(material): ConceptSet\n+answerQuestion(...): AnswerDraft\n+generateStudyPlan(...): StudyPlan\n+generateFlashcards(...): FlashcardDeck\n+generateQuiz(...): Quiz'));
add(klass(700, 1720, 470, 220, '<<Simple Factory>>\nStudyResourceFactory\n--\n+createResource(type, source, draft, ...): StudyResource\n+sourceHash(text): String\n--\nCreates Summary, ConceptSet, StudyPlan,\nFlashcardDeck and Quiz from validated drafts.\nAlso builds StudySession objects from Java times.'));
add(klass(1350, 1720, 500, 190, 'StudyScheduler\n--\n+allocate(courseId, profile, request, events, now)\n : List<Instant>\n--\nChecks availability, shared weekly budget,\ncommitments and upcoming academic deadlines.'));
add(klass(70, 2100, 420, 180, 'ContentAgent\n--\n+summarize(material): Draft\n+extractConcepts(material): ConceptDraft\n+answerQuestion(...): AnswerDraft\n--\nSections, citations and one output repair.'));
add(klass(700, 2100, 470, 180, 'PlanningAgent\n--\n+generateStudyPlan(course, profile, request,\n materials, events): Draft\n--\nChooses topics/activities, not start times.\nReads recent grades through GradeRepository.'));
add(klass(1350, 2100, 500, 180, 'AssessmentAgent\n--\n+generateFlashcards(...): FlashcardDraft\n+generateQuiz(...): QuizGenerator.Draft\n--\nValidates cards and delegates quiz generation.'));
add(klass(70, 2420, 420, 130, 'CourseContextRetriever\n--\n+retrieve(materials, question, history)\n+isFollowUp / isOverview\n--\nRanks passages without embeddings.'));
add(klass(700, 2420, 470, 150, '<<Singleton>>\nAIEngine\n--\n-AIEngine()\n--\n+getInstance(): AIEngine {static}\n+generate(context, instruction, settings, ...): Completion'));
add(klass(1350, 2420, 500, 130, 'QuizGenerator\n--\n+generate(course, request, materials): Draft\n--\nBuilds source blanks, validates keys/choices,\nrequires exact question count.'));
add(relation([[560, 1830], [700, 1830]], '->', 'creates'));
add(relation([[560, 1890], [630, 1890], [630, 1990], [1600, 1990], [1600, 1910]], '->', 'allocates times'));
add(relation([[300, 1950], [300, 2100]], '->', 'uses'));
add(relation([[520, 1950], [520, 2010], [935, 2010], [935, 2100]], '->', 'uses'));
add(relation([[540, 1950], [540, 2050], [1600, 2050], [1600, 2100]], '->', 'uses'));
add(relation([[280, 2280], [280, 2420]], '->', 'retrieves'));
add(relation([[490, 2240], [630, 2240], [630, 2370], [850, 2370], [850, 2420]], '->', 'generate'));
add(relation([[935, 2280], [935, 2420]], '->', 'generate'));
add(relation([[1350, 2240], [1260, 2240], [1260, 2370], [1010, 2370], [1010, 2420]], '->', 'generate'));
add(relation([[1600, 2280], [1600, 2420]], '->', 'delegates'));
add(relation([[1350, 2500], [1230, 2500], [1230, 2590], [1010, 2590], [1010, 2570]], '->', 'generate'));

add(packageBox(1990, 20, 1830, 1050, 'D. Observer and persisted calendar state'));
add(klass(2040, 100, 480, 170, '<<interface>>\nScheduleSubject\n--\n+attach(observer: ScheduleObserver)\n+detach(observer: ScheduleObserver)\n+notifyObservers()'));
add(klass(3000, 100, 620, 120, '<<interface>>\nScheduleObserver\n--\n+update(source: ScheduleSubject)'));
add(klass(2040, 390, 320, 160, '<<reference>>\nCourse / StudyPlan / Quiz\n--\nEach implements ScheduleSubject.\nEach owns a transient observer set.'));
add(klass(3000, 390, 620, 200, '<<ConcreteObserver>>\nCalendar\n--\n-owner: UUID; -repository: PlanningRepository\n--\n+update(source: ScheduleSubject)\n+viewEvents(from, to): List<CalendarEvent>\n+planningEvents(profile, request)\n+addEvent(event); +removeEvent(course, event)'));
add(klass(2040, 700, 480, 190, '<<record>>\nStudyProfile\n--\nownerId; availableStudyTime (weekly minutes)\nstudyPreferences, studyHabits, zoneId\navailability: List<Availability>\n--\n+updateAvailability(minutes, zone, windows)\n+updatePreferences(preferences, habits)'));
add(klass(2690, 740, 480, 150, '<<record>>\nCalendarEvent\n--\neventId, ownerId, courseId, planId, quizId\ntype, title, sourceKind\nstartTime, endTime: Instant\n+dateMarker(): boolean'));
add(klass(3320, 740, 430, 150, '<<record>>\nQuizSchedule\n--\nquizId, courseId, ownerId\ntitle: String\nstartTime, endTime: Instant'));
add(relation([[2520, 170], [3000, 170]], '->', 'notify update(this)'));
add(relation([[2200, 390], [2200, 270]], '.|>'));
add(relation([[3300, 390], [3300, 220]], '.|>'));
add(relation([[3310, 590], [3310, 650], [2930, 650], [2930, 740]], '->', 'stored events'));
add(relation([[3460, 590], [3460, 740]], '->', 'quiz date'));
add(note(2040, 940, 1700, 90, 'Calendar.update handles Course date markers, StudyPlan sessions and explicit Quiz schedules.\nCourseService, PlanPersistence and CalendarPersistence save each source and its events in the same transaction.\nProfiles are shared across courses by owner. Calendar changes affect the next plan; existing plans are not silently regenerated.'));

add(packageBox(1990, 1130, 1830, 1480, 'E. Quiz attempts and Strategy grading'));
add(klass(2040, 1210, 450, 160, '<<reference>>\nQuiz\n--\n+startQuiz(): Quiz.View (keys hidden)\n+submitQuiz(attempt, service): GradeResult'));
add(klass(3000, 1210, 740, 160, '<<record>>\nQuizAttempt\n--\nattemptId, quizId: UUID; version: int\ncreatedAt, submittedAt: Instant; responses: Map<UUID, String>\n--\nDrafts can be resumed; finished responses are immutable.'));
add(klass(2040, 1510, 650, 200, '<<Strategy context; prototype per operation>>\nQuizGradingService\n--\n-strategy: GradingStrategy\n--\n+setStrategy(strategy)\n+gradeQuiz(quiz, attempt): GradeResult\n--\nSelects strategy per question; Java computes weighted totals.'));
add(klass(3000, 1510, 740, 140, '<<interface>>\nGradingStrategy\n--\n+grade(question: QuizQuestion, response: String,\n budget: GradingBudget): GradeResult.QuestionGrade'));
add(klass(2790, 1840, 450, 170, 'DeterministicGradingStrategy\n--\n+grade(...): QuestionGrade\n--\nMultiple-choice key comparison.\nBinary choices supported when present.\nNo model call.'));
add(klass(3300, 1840, 450, 220, 'AIGradingStrategy\n--\n+grade(...): QuestionGrade\n--\nNormalized exact short-answer match first.\nOtherwise AI verdict + one repair;\nJava maps verdict to points and feedback.\nUses AIEngine.getInstance().generate(...).'));
add(klass(2040, 2170, 650, 210, '<<record>>\nGradeResult\n--\ngradeId, quizId, attemptId; gradedAt\nearnedPoints, totalPoints, percentage\nfeedback; questions: List<QuestionGrade>\nweakAreas: List<String>; model; usage counters'));
add(klass(3000, 2220, 740, 150, 'QuizSubmissionPersistence\n--\n+submit(attempt, result)\n--\nVersion-check and finish attempt, then save grade in one\ntransaction through QuizRepository and GradeRepository.'));
add(relation([[2490, 1290], [3000, 1290]], '<-', 'quizId'));
add(relation([[2290, 1370], [2290, 1510]], '->', 'gradeQuiz'));
add(relation([[2690, 1580], [3000, 1580]], '->', 'setStrategy / grade'));
add(relation([[3000, 1840], [3000, 1750], [3200, 1750], [3200, 1650]], '.|>'));
add(relation([[3500, 1840], [3500, 1650]], '.|>'));
add(relation([[2300, 1710], [2300, 2170]], '->', 'creates'));
add(relation([[3000, 2300], [2690, 2300]], '->', 'stores result'));
add(note(2040, 2450, 1700, 110, 'QuizService checks ownership, attempt versions and complete responses before grading.\nNew submissions finish and save grades atomically. Reopening a saved grade does not call AI.\nOlder finished attempts can be graded once; failures leave saved responses and earlier results unchanged.\nPlanningAgent reads recent GradeRepository results when the student next generates a plan.'));
save('UML diagrams/UML-Diagram.uxf', classes, 'UML diagrams/UML-Diagram.uxf', 'Updated domain classes and all five planned patterns');

// Supplemental architecture view: actual frontend -> REST -> service -> storage types.
const layers = [packageBox(20, 20, 2440, 2280, 'Implemented API and storage layers (supplement to the Stage 1 class diagram)')];
layers.push(note(60, 70, 2320, 90, 'Vaadin panels call frontend CourseApi; StudyPlannerCli sends HTTP requests directly to the same authenticated REST API.\nSecurityConfiguration and CsrfController protect requests; ApiExceptionHandler returns safe errors.\nThe diagram shows selected methods and dependencies, not every helper, DTO, overload or injected field.'));
const rows = [
  ['MainView', 'CourseController', 'CourseService', 'CourseRepository', 'JdbcCourseRepository', 'createCourse / viewCourses / getCourse'],
  ['CourseMaterialsPanel', 'CourseController', 'MaterialService', 'MaterialRepository', 'JdbcMaterialRepository', 'uploadMaterial / listMaterials / getMaterial / download'],
  ['SummaryActions', 'SummaryController', 'SummaryService', 'SummaryRepository', 'JdbcSummaryRepository', 'summarize / getSummary'],
  ['ConceptActions', 'ConceptSetController', 'ConceptSetService', 'ConceptSetRepository', 'JdbcConceptSetRepository', 'extractConcepts / getConceptSet'],
  ['CourseChatPanel', 'ChatController', 'ChatService', 'ChatRepository', 'JdbcChatRepository', 'askQuestion / viewHistory'],
  ['StudyPlanningPanel', 'PlanningController', 'PlanningService', 'PlanningRepository', null, 'profile / saveProfile / state / generate'],
  ['FlashcardPanel', 'FlashcardController', 'FlashcardService', 'FlashcardRepository', null, 'generate / get / list'],
  ['QuizPanel', 'QuizController', 'QuizService', 'QuizRepository', null, 'generate / start / save / attempt / gradeSaved'],
  ['CalendarPanel', 'CalendarController', 'CalendarService', 'PlanningRepository', null, 'view / add / remove']
];
rows.forEach((r, i) => {
  const y = 220 + i * 220;
  layers.push(klass(60, y, 350, 100, `<<frontend>>\n${r[0]}\n--\nUses CourseApi`));
  layers.push(klass(520, y, 350, 100, `${r[1]}\n--\nAuthenticated REST endpoint`));
  layers.push(klass(990, y, 570, 120, `${r[2]}\n--\n+${r[5].replaceAll(' / ', '() / ')}()\n--\nOwnership checks and operation coordination`));
  layers.push(klass(1700, y, 350, 100, `${r[4] ? '<<interface>>\n' : '<<JDBC repository>>\n'}${r[3]}\n--\nSaved domain data in H2`));
  if (r[4]) {
    layers.push(klass(2140, y, 280, 100, `${r[4]}\n--\nSQL implementation`));
    layers.push(relation([[2140, y + 50], [2050, y + 50]], '.|>'));
  }
  layers.push(relation([[410, y + 50], [520, y + 50]], '.>', 'REST'));
  layers.push(relation([[870, y + 50], [990, y + 50]], '->'));
  layers.push(relation([[1560, y + 50], [1700, y + 50]], '->'));
});
layers.push(note(60, 2220, 2350, 60, 'Generation services also call Course / StudyAssistantFacade. Planning uses PlanPersistence; grading uses QuizSubmissionPersistence; calendar uses CalendarPersistence.\nThese transaction services and the detailed calls are shown in SD01-SD06. FlashcardRepository, QuizRepository, GradeRepository and PlanningRepository are concrete JDBC classes.'));
save('UML diagrams/Implementation-Layers.uxf', layers, null, 'Additional frontend, REST, application service and storage class view');

// Use cases keep the original IDs. UC11 replaces the original diagram's S01 label.
const usecases = [element('UMLGeneric', 300, 30, 1770, 2390, 'Study Planner - implemented Stage 2 system\nhalign=left'),
  element('UMLActor', 50, 1040, 140, 130, 'Student / User'),
  element('UMLActor', 2210, 1010, 220, 150, 'Ollama / compatible\nAI provider')];
const main = [
  ['UC01', 'Create Course', 150], ['UC02', 'Upload Learning Materials', 310], ['UC03', 'Generate / regenerate Summary', 470],
  ['UC04', 'Extract / regenerate Concepts', 630], ['UC05', 'Ask Course Question / Follow-up', 790],
  ['UC06', 'Generate / regenerate Study Plan', 950], ['UC07', 'Generate / study Flashcards', 1190],
  ['UC08', 'Generate Quiz', 1350], ['UC09', 'Attempt / submit Quiz and view Grade', 1510],
  ['UC10', 'View Calendar', 1830], ['UC10.1', 'Manage Events / schedule saved Quiz', 1990],
  ['UC11', 'Maintain Study Profile', 2180]
];
for (const [id, name, y] of main) {
  usecases.push(element('UMLUseCase', 390, y, 430, 90, `${id}\n${name}`));
  if (id !== 'UC10.1') usecases.push(relation([[190, 1100], [265, 1100], [265, y + 45], [390, y + 45]], '-'));
}
const helper = (x, y, w, text) => usecases.push(element('UMLUseCase', x, y, w, 90, text));
helper(1110, 310, 420, 'Process uploaded material\n(validate, extract text, store original)');
helper(1110, 470, 420, 'Summarize content with AI\nand validate source quotations');
helper(1110, 630, 420, 'Extract concepts with AI\nand validate source quotations');
helper(1110, 790, 420, 'Retrieve course passages\nand generate a supported answer');
helper(1110, 950, 420, 'Recommend study topics\nand activities with AI');
helper(1590, 950, 410, 'Allocate valid times in Java\nand save StudyPlan');
helper(1590, 1080, 410, 'Synchronize generated\nsessions with Calendar');
helper(1110, 1190, 420, 'Generate flashcard content\nand validate source answers');
helper(1110, 1350, 420, 'Select phrases / distractors with AI;\nJava builds source-based questions');
helper(1110, 1510, 420, 'Grade Quiz\n(select strategy per question)');
helper(1590, 1450, 410, 'Grade choice answers\nusing the saved key');
helper(1590, 1590, 410, 'Grade unmatched short answers\nwith AI; Java computes marks');
helper(1110, 1720, 420, 'Save / resume Draft attempt');
helper(1110, 1990, 420, 'Validate event changes\nand save / synchronize events');
helper(1110, 2180, 420, 'View saved resources, chat,\nplans, decks, quizzes and grades');
usecases.push(relation([[820, 355], [1110, 355]], '.>', '<<include>>'));
for (const y of [470, 630, 790, 950, 1190, 1350, 1510]) usecases.push(relation([[820, y + 45], [1110, y + 45]], '.>', '<<include>>'));
usecases.push(relation([[820, 1020], [990, 1020], [990, 1050], [1770, 1050], [1770, 1040]], '.>', '<<include>>'));
usecases.push(relation([[1795, 1040], [1795, 1080]], '.>', '<<include>>'));
usecases.push(relation([[1590, 1495], [1530, 1555]], '.>', '<<extend>>\n[choice question]'));
usecases.push(relation([[1590, 1635], [1530, 1570]], '.>', '<<extend>>\n[semantic evaluation needed]'));
usecases.push(relation([[1110, 1765], [820, 1580]], '.>', '<<extend>>\n[save / resume]'));
usecases.push(relation([[605, 1990], [605, 1920]], '.>', '<<extend>>\n[event change selected]'));
usecases.push(relation([[820, 2035], [1110, 2035]], '.>', '<<include>>'));
// AI associations are routed in the right-hand gutter, outside the system boundary.
for (const y of [515, 675, 835, 1235, 1395]) usecases.push(relation([[1530, y], [2110, y], [2110, 1080], [2210, 1080]], '-'));
usecases.push(relation([[1530, 995], [1560, 995], [1560, 920], [2110, 920], [2110, 1080], [2210, 1080]], '-'));
usecases.push(relation([[2000, 1635], [2140, 1635], [2140, 1110], [2210, 1110]], '-'));
usecases.push(relation([[190, 1130], [230, 1130], [230, 2330], [1000, 2330], [1000, 2225], [1110, 2225]], '-'));
usecases.push(note(1590, 1790, 410, 160, 'Calendar actions are deterministic.\nF06 combines AI recommendations\nwith Java scheduling. Course date\nmarkers, generated sessions and\nexplicit quiz dates use Observer.'));
usecases.push(note(1590, 2110, 410, 220, 'UC11 is S01 in the Stage 1 picture\nand UC-11 in the Stage 1 report.\n\nA matching short answer needs no AI.\nDrafts hide answer keys; finished\nattempts expose source review.\n\nAuthentication is a precondition,\nnot a counted feature.'));
save('Use-Case diagrams/Use-Case-Diagram.uxf', usecases, 'Use-Case diagrams/Use-Case-Diagram.uxf', 'Implemented F01-F10 and UC11, optional paths and AI boundary');

fs.writeFileSync(path.join(output, 'manifest.json'), JSON.stringify({
  implementation: 'Working-tree implementation, 2026-11-10. Originals are not overwritten.',
  artifacts
}, null, 2) + '\n');
console.log(`Generated ${artifacts.length} editable UMLet diagrams in ${path.relative(root, output)}.`);
