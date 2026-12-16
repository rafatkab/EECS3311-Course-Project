# Study Planner — EECS 3311

Courses, uploaded materials, AI summaries and concepts, course chat, study plans,
flashcards, quizzes, grading, and a calendar. The browser and command-line interfaces
use the same backend and database.

For KUMA evaluation setup and the `--eval-session` entry point, see
[course-demo/README.md](course-demo/README.md).

Stage 3 deterministic test coverage, results, and the documented regression fix
are in [documentation/testing/stage3-step4.md](documentation/testing/stage3-step4.md).

These instructions use **Windows PowerShell**. Keep the backend and frontend running
in **separate terminals**. Follow the steps in order on your first run.

| Component | Technology | Default address |
|---|---|---|
| Frontend | Java / Vaadin Flow 24.10.7 | http://localhost:8080 |
| Backend | Java / Spring Boot 3.5.16 / H2 | http://localhost:8081 |
| AI service | Local Ollama with `qwen2.5:1.5b` | http://localhost:11434 |

## 1. Prerequisites and Java setup

Install **Git**, a **JDK 17** (not just a Java runtime), and
[Ollama for Windows](https://docs.ollama.com/windows) for the AI features.
The Maven wrappers download Maven and project dependencies. Vaadin manages its
frontend tooling during the build; normal setup does not need a separate Maven
installation or an `npm install` command. The first build and model download need
internet access and may take several minutes.

Clone the project, or open PowerShell in the root of an existing checkout:

```powershell
git clone https://github.com/rafatkab/EECS3311-Course-Project.git
cd EECS3311-Course-Project
```

Set Java in **each new terminal**. Replace the example with your actual JDK folder.
`JAVA_HOME` must point to the JDK directory, not its `bin` folder or `java.exe`.

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
java -version
javac -version
```

Both version commands should report Java 17. `$env:` assignments affect this terminal
and programs started from it. To save `JAVA_HOME` for future terminals, run this once
and reopen the terminals:

```powershell
[Environment]::SetEnvironmentVariable('JAVA_HOME', 'C:\Program Files\Java\jdk-17', 'User')
```

If `java` is missing or still uses a different version, add `$env:JAVA_HOME\bin` to
that terminal's `Path` as shown above.

## 2. Configure and start the backend — terminal 1

From the project root, create a local configuration file on the first run:

```powershell
cd backend
if (-not (Test-Path .\config.local.properties)) {
    Copy-Item .\config.local.properties.example .\config.local.properties
}
notepad .\config.local.properties
```

Set the following properties. Choose your own password and replace the placeholder;
keep the property names exactly as shown:

```properties
study.auth.username=student
study.auth.password=REPLACE_WITH_YOUR_LOCAL_PASSWORD
study.ai.base-url=http://localhost:11434/v1
study.ai.model=qwen2.5:1.5b
study.ai.api-key=
study.ai.token-limit-field=max_tokens
```

Save the file. **There is no built-in default password.** The backend rejects a
missing password or the example placeholder. For a first setup, letters and numbers
avoid `.properties` escape rules. Use this same account in the browser and CLI.
There is no sign-up page. Keep the username stable: changing it gives you a different
course owner identity and does not transfer existing courses.

Start the backend from `backend/`, after setting Java as in step 1:

```powershell
$env:BACKEND_PORT='8081'
.\mvnw.cmd spring-boot:run
```

Keep that terminal running. Open http://localhost:8081/actuator/health in a browser
or run the following from another terminal:

```powershell
Invoke-RestMethod http://localhost:8081/actuator/health
```

A working backend reports `status: UP`. Port 8081 is the API, not the graphical
application; its root URL may return an error.

H2 creates its database automatically under `backend/data/`. No separate database
installation or manual schema setup is needed. Saved courses and resources survive
restarts. Always launch from `backend/` so the database and local settings use the
expected paths. Run **only one backend** against this database.

## 3. Configure and start the frontend — terminal 2

Open a **new PowerShell terminal in the project root**, set Java as in step 1, then:

```powershell
cd frontend
$env:PORT='8080'
$env:BACKEND_URL='http://localhost:8081'
.\mvnw.cmd spring-boot:run
```

Keep this terminal running. Wait for startup/frontend preparation to finish, then
open **http://localhost:8080**. Sign in with the username and password from step 2.
The frontend has no separate password configuration.

If the backend uses a different port, update `BACKEND_URL` in the frontend and CLI
terminals. Restart the frontend after changing its environment variables.

## 4. Set up Ollama

Download the model named in the backend configuration:

```powershell
ollama pull qwen2.5:1.5b
ollama list
Invoke-RestMethod http://localhost:11434/api/tags
```

The model should appear in the list, and the last command should return the local
service's model information. Ollama for Windows normally runs in the background.
If it is not running, start it in another terminal:

```powershell
ollama serve
```

Do not start a second Ollama server if port 11434 is already in use. Keep Ollama
running during AI generation. The model name must match `study.ai.model` exactly.
Local Ollama needs **no API key**; leave `study.ai.api-key` empty. Restart the backend
if you change its model or configuration.

Course creation, uploads, and reading saved results work without Ollama. Generating
new summaries, concepts, chat answers, plans, flashcards, quizzes, and AI-assisted
grades needs the configured AI service. AI output still needs review.

## 5. Use the CLI — terminal 3

Open PowerShell in the **project root**, set Java as in step 1, and configure the
CLI to use the same account as the backend. The frontend is not needed for CLI-only use.

```powershell
$env:STUDY_USERNAME='student'
$env:BACKEND_URL='http://localhost:8081'
java cli/StudyPlannerCli.java help
java cli/StudyPlannerCli.java list
```

Use your configured username, for example `admin` if that is your account. The CLI
does **not** read `backend/config.local.properties`. Enter the same password when
prompted; it is hidden while typing. A `STUDY_PASSWORD` environment variable bypasses
the prompt. Clear an old value if the CLI keeps using the wrong password:

```powershell
Remove-Item Env:STUDY_PASSWORD -ErrorAction SilentlyContinue
```

For automation, set a password for this terminal without typing it into command history:

```powershell
$cliPassword=Read-Host 'Backend password' -AsSecureString
$env:STUDY_PASSWORD=[System.Net.NetworkCredential]::new('', $cliPassword).Password
java cli/StudyPlannerCli.java list
Remove-Item Env:STUDY_PASSWORD
```

Create a course with dates based on today, then list it:

```powershell
$courseStart=(Get-Date).ToString('yyyy-MM-dd')
$courseEnd=(Get-Date).AddDays(90).ToString('yyyy-MM-dd')
java cli/StudyPlannerCli.java create "Software Design" "Design patterns and UML" $courseStart $courseEnd
java cli/StudyPlannerCli.java list
```

Commands print JSON. Copy the returned `courseId` and replace `COURSE_ID` below
with that UUID, **not the course name**. Other uppercase placeholders also need
actual IDs from previous results; do not type them literally.

```powershell
java cli/StudyPlannerCli.java upload COURSE_ID documentation/samples/f02-notes.txt
java cli/StudyPlannerCli.java materials COURSE_ID
java cli/StudyPlannerCli.java content COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java summarize COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java summary COURSE_ID MATERIAL_ID
```

Keep file paths containing spaces in quotes. Original file downloads use the GUI.
Run each command on one line, without a trailing `\`.

## Environment variables instead of the backend file

The local file in step 2 is the recommended setup. To use environment variables
instead, run this from `backend/` after setting Java. You do not need to copy the
example file for this method:

```powershell
$env:STUDY_AUTH_USERNAME='student'
$backendPassword=Read-Host 'Choose the backend password' -AsSecureString
$env:STUDY_AUTH_PASSWORD=[System.Net.NetworkCredential]::new('', $backendPassword).Password
$env:STUDY_AI_BASE_URL='http://localhost:11434/v1'
$env:STUDY_AI_MODEL='qwen2.5:1.5b'
$env:STUDY_AI_API_KEY=''
$env:STUDY_AI_TOKEN_LIMIT_FIELD='max_tokens'
$env:BACKEND_PORT='8081'
.\mvnw.cmd spring-boot:run
```

These names map directly to Spring settings and also override matching values in
an existing local file. They last for this terminal only; repeat them in a new
terminal for environment-only setup. Configure the CLI's separate `STUDY_USERNAME`
and optional `STUDY_PASSWORD` in its own terminal as described in step 5.

| Variable | Used by | Meaning / default |
|---|---|---|
| `JAVA_HOME` | Maven and CLI setup | Installed JDK folder; add its `bin` to `Path` |
| `BACKEND_PORT` | Backend | API port; `8081` |
| `PORT` | Frontend | Browser app port; `8080` |
| `BACKEND_URL` | Frontend and CLI | Backend address; `http://localhost:8081` |
| `STUDY_AUTH_USERNAME` | Backend | Override `study.auth.username` |
| `STUDY_AUTH_PASSWORD` | Backend | Override `study.auth.password`; required |
| `STUDY_AI_BASE_URL` | Backend | Override `study.ai.base-url`; local Ollama uses `http://localhost:11434/v1` |
| `STUDY_AI_MODEL` | Backend | Override `study.ai.model`; must match an installed model |
| `STUDY_AI_API_KEY` | Backend | Override `study.ai.api-key`; empty for local Ollama |
| `STUDY_AI_TOKEN_LIMIT_FIELD` | Backend | Override `study.ai.token-limit-field`; `max_tokens` for Ollama |
| `STUDY_DB_URL` | Backend | Database URL; `jdbc:h2:file:./data/study-planner` |
| `STUDY_USERNAME` | CLI; backend fallback | CLI username; `student` |
| `STUDY_PASSWORD` | CLI; backend fallback | CLI password; absent means an interactive password prompt |

The backend also supports `STUDY_USERNAME`/`STUDY_PASSWORD` and the aliases
`LLM_BASE_URL`, `LLM_MODEL`, `LLM_API_KEY`, and `LLM_TOKEN_LIMIT_FIELD` through
`application.properties`. Explicit values in `config.local.properties` take priority
over those aliases. Use the direct `STUDY_AUTH_*` and `STUDY_AI_*` names above when
environment settings need to override the local file.

**`.env` and `.env.local` are not loaded automatically.** Putting settings in them
does not configure the Maven/Java commands. Use the supported properties file or
actual shell environment variables. Do not put passwords or real API keys in scripts
committed to Git. The local properties file, database, and `.env*` files are ignored;
the committed example configuration contains placeholders only.

## Using the features

| Feature | Browser workflow |
|---|---|
| F01 Courses | Dashboard → Create course |
| F02 Materials | Open course → Upload learning materials / View text / Download original |
| F03 Summaries | Material → Summarize document / View saved summary / Regenerate summary |
| F04 Concepts | Material → Extract Concepts / View saved concepts / Regenerate concepts |
| F05 Questions | Course chat → Send question; expand source quotations |
| F06 Plans and UC-11 profile | Study plan and availability → save profile, then generate plan |
| F07 Flashcards | Generate → Show answer → Previous/Next card; reopen Saved decks |
| F08 Quizzes | Generate → Start quiz → Save quiz draft; resume a saved attempt |
| F09 Grading | Answer every question → Submit quiz for grading; reopen saved results |
| F10 Calendar | Dashboard → Calendar → views, manual events, saved-quiz scheduling |

More CLI examples, from the project root:

```powershell
java cli/StudyPlannerCli.java extract-concepts COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java concepts COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java regenerate-concepts COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java regenerate-summary COURSE_ID MATERIAL_ID
java cli/StudyPlannerCli.java ask COURSE_ID "What are the main concepts in these notes?"
java cli/StudyPlannerCli.java history COURSE_ID
java cli/StudyPlannerCli.java save-profile documentation/samples/study-profile.json
java cli/StudyPlannerCli.java profile
java cli/StudyPlannerCli.java generate-plan COURSE_ID documentation/samples/study-plan-request.json
java cli/StudyPlannerCli.java plan COURSE_ID
java cli/StudyPlannerCli.java flashcards COURSE_ID documentation/samples/flashcard-request.json
java cli/StudyPlannerCli.java decks COURSE_ID
java cli/StudyPlannerCli.java deck COURSE_ID DECK_ID
java cli/StudyPlannerCli.java generate-quiz COURSE_ID documentation/samples/quiz-request.json
java cli/StudyPlannerCli.java quizzes COURSE_ID
java cli/StudyPlannerCli.java quiz COURSE_ID QUIZ_ID
java cli/StudyPlannerCli.java start-quiz COURSE_ID QUIZ_ID
java cli/StudyPlannerCli.java quiz-attempts COURSE_ID QUIZ_ID
java cli/StudyPlannerCli.java quiz-attempt COURSE_ID QUIZ_ID ATTEMPT_ID
java cli/StudyPlannerCli.java save-quiz COURSE_ID QUIZ_ID ATTEMPT_ID RESPONSES_JSON_FILE
java cli/StudyPlannerCli.java finish-quiz COURSE_ID QUIZ_ID ATTEMPT_ID RESPONSES_JSON_FILE
java cli/StudyPlannerCli.java grade-quiz COURSE_ID QUIZ_ID ATTEMPT_ID
java cli/StudyPlannerCli.java calendar FROM_INSTANT TO_INSTANT
java cli/StudyPlannerCli.java calendar-add documentation/samples/calendar-event.json
java cli/StudyPlannerCli.java calendar-remove EVENT_ID
```

Before using sample JSON, replace placeholder IDs and adjust dates to your course.
A study plan must start **today or later**, fit inside the course's dates, and fit
saved availability. Calendar timestamps use ISO instants such as
`2026-11-20T15:00:00Z`. The GUI displays times in the profile's time zone. Empty
material lists use all course materials. Input files must already exist.

`start-quiz` creates an empty attempt; it does not complete it. An answers file uses
the current attempt `version` and actual question IDs:

```json
{
  "version": 0,
  "responses": {
    "REPLACE_WITH_QUESTION_UUID": "Your answer"
  }
}
```

Include every question when finishing. For multiple choice, copy a listed option
exactly. Draft saves return a new version; use it for the next save/submission.
Finished attempts are read-only; start another attempt to retry. Failed grading
keeps saved drafts and leaves the attempt editable.

For limits, API routes, and detailed feature behavior, see the
[backend README](backend/README.md) and [frontend README](frontend/README.md).
Quotations identify sources but do not guarantee accurate AI explanations or grades.

## Build and verification

These checks are separate from the startup commands:

```powershell
# From the project root:
cd backend
.\mvnw.cmd clean verify
cd ..\frontend
.\mvnw.cmd package -Pproduction
cd ..
```

After building, you may run the JARs instead of the Maven development commands:

```powershell
# Terminal 1, from backend/, with its configuration set:
java -jar target/backend-0.0.1-SNAPSHOT.jar
# Terminal 2, from frontend/, with BACKEND_URL set:
java -jar target/frontend-0.0.1-SNAPSHOT.jar
```

Use either Maven or the JAR for each app, not both on the same ports/database.
Stop a foreground server with **Ctrl+C** in its terminal. A forced stop can appear
as a Maven failure even if compilation succeeded.

Optional browser/CLI checks need Node.js, Chrome, and both built JARs. From the root:

```powershell
npm.cmd install --prefix frontend/target/browser-tools --no-package-lock --no-audit --no-fund playwright-core
.\scripts\verify-f01.ps1 -IncludeF10
# Real Ollama checks; download/start the model first:
.\scripts\verify-f03-live.ps1 -IncludeF04
.\scripts\verify-f06-live.ps1 -IncludeF10
```

The main script uses a test-only AI provider and checks integration, not model
quality. It creates isolated data under `backend/target/` and uses ports **8090–8092**.
The live scripts use real Ollama with separate test data. Scripts stop only their
own servers. `CHROME_PATH` overrides the browser executable path. Browser test
packages are optional; they are not needed to run the app.

If PowerShell blocks these repository scripts with “running scripts is disabled,”
run the script in a separate process with a temporary policy override:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verify-f01.ps1 -IncludeF10
```

This applies only to that process and does not change your saved execution policy.

## Troubleshooting

| Problem | What to check |
|---|---|
| Java missing or wrong version | Set `JAVA_HOME` and prepend its `bin` to `Path` in that terminal; check `java -version` and `javac -version`. |
| Missing-password startup error | Set your password in the backend local file or `STUDY_AUTH_PASSWORD`; replace the example placeholder. |
| Sign-in or CLI authentication fails | Match the backend account. CLI defaults to `student`; set `STUDY_USERNAME` and clear an old `STUDY_PASSWORD`. |
| Database already in use / file locked | Stop the other backend. Do not delete the database to fix a lock. |
| Port already in use | Stop the existing server, or change `PORT` / `BACKEND_PORT` and update `BACKEND_URL` to match. |
| Frontend cannot reach backend | Check `/actuator/health`, the backend terminal, and `BACKEND_URL`. |
| AI unavailable | Check `ollama list`, `/api/tags`, the model name, and the backend's `/v1` base URL. |
| `Request failed: some-file.json` | Check that the file exists; run from the project root or use a full path. Try `Test-Path .\some-file.json`. |
| Invalid UUID | Use an actual returned ID, not a course or material name. |
| Plan dates rejected | Update the JSON dates to today or later and inside the course's dates. |
| Upload rejected | Use readable PDF/DOCX/UTF-8 TXT files, up to 10 MiB each and 10 per request. Scans need external OCR. |
| AI output rejected or timed out | Check the material and model settings; retry with fewer questions/cards or a smaller source selection. Existing saved results are kept. |

## Project documentation

- [Stage 2 implementation report](<documentation/reports/EECS 3311 Course Project - Stage 2.pdf>)
- [Updated diagrams](documentation/diagrams/stage2/README.md)
- [Sample materials and request files](documentation/samples/)

For macOS/Linux, use `sh mvnw` in each app folder instead of `.\mvnw.cmd` and your
shell's `export NAME=value` syntax instead of `$env:`. The command blocks above
are PowerShell examples.
