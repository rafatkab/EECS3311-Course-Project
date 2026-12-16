# Study Planner with the supplied KUMA template

**Current default:** `--eval-session` uses F05 chat and matches `requirement.md`.
The additional services require `EVAL_MODE=expanded`; see
[Expanded evaluation](EXPANDED-EVALUATION.md) for that optional mode.
The chat instructions below also record the original evaluation setup.

This is the active evaluation directory. Start with the supplied
[READ-ME-FIRST.txt](READ-ME-FIRST.txt) and
[KUMA-Guide.pdf](KUMA-Guide.pdf). Commands below use Windows PowerShell from the
repository root unless stated otherwise. The old `evaluation/` directory is a
historical archive and no longer contains a runnable evaluation setup.

The supplied `evaluate.py`, `preflight.py`, `java_session.py`, `local_model.py`,
`check_kuma.py`, `Dockerfile`, `.dockerignore`, and `java-example/` sources are
unchanged. [template-manifest.json](template-manifest.json) records their original
SHA-256 hashes. The project-specific additions are its Java entry point and trace
capture, the bundled course material, [requirement.md](requirement.md), this README,
and the optional PowerShell build helper. See [VALIDATION.md](VALIDATION.md) for
the audit, results, evidence paths, and remaining work.

## 1. Run the supplied example

Prerequisites: JDK 17 and Docker Desktop's Linux engine. The project's Maven
wrapper replaces the standalone `mvn` prerequisite; the supplied example POM is
not changed.

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
.\course-demo\setup.ps1 -Agent example
$env:PREFLIGHT_EXPECTED='["391","782"]'
$results=(Resolve-Path .\course-demo\results).Path
docker run --rm -e PREFLIGHT_MOCK_MODEL=1 -e PREFLIGHT_EXPECTED --mount "type=bind,source=$results,target=/results" java-agent-eval:example python preflight.py
Remove-Item Env:PREFLIGHT_EXPECTED
```

Expected: execution PASS for two Inputs, with saved outputs `391` and `782`.
The supplied model fixture uses the real OpenAI Java SDK and automatic OTel
instrumentation. Missing custom-tool observations and filtered metadata remain
visible as diagnostics. The example's fixture is not the project model.

## 2. Build the actual project

```powershell
.\course-demo\setup.ps1
docker run --rm java-agent-eval:course kuma quickstart
```

The helper runs `backend/mvnw.cmd -B package` from `backend/`, copies
`backend/target/backend-0.0.1-SNAPSHOT.jar` to `course-demo/my-agent.jar`, and
builds `java-agent-eval:course` with the supplied Dockerfile. It never starts
official evaluation. Its name and interface are additions to this project, not
part of the supplied template. Manual equivalents:

```powershell
Push-Location backend
.\mvnw.cmd -B package
Pop-Location
Copy-Item .\backend\target\backend-0.0.1-SNAPSHOT.jar .\course-demo\my-agent.jar
docker build -t java-agent-eval:course .\course-demo
```

The exact evaluation entry point is
`java -jar course-demo/my-agent.jar --eval-session`. It waits for the supplied
runner's JSON-line requests. Normal startup without the flag still starts the
HTTP backend. The real service path is `ChatService -> StudyAssistantFacade ->
ContentAgent -> AIEngine`, with local source retrieval and JDBC chat history.
The current adapter exposes **F05 course chat only**, not all application features.

It creates an isolated in-memory database, one Software Design course, one
public text material, and empty history. It does not load personal application
records or `backend/config.local.properties`. Use the normal model environment
variables. The model name defaults to `qwen2.5:1.5b`; the base URL defaults to
`http://localhost:11434/v1`. The course fixture is inside the JAR, so neither
the Dockerfile nor its build allowlist needs changing.

## 3. Run the supplied preflight with the real model

The existing local service is the Docker container `study-planner-ollama`,
with `qwen2.5:1.5b` stored in a persistent named volume. If stopped, start it:

```powershell
docker start study-planner-ollama
docker exec study-planner-ollama ollama list
```

For first-time setup on another machine, create the service and download the model:

```powershell
docker run -d --name study-planner-ollama -v study-planner-ollama:/root/.ollama -p 127.0.0.1:11434:11434 ollama/ollama
docker exec study-planner-ollama ollama pull qwen2.5:1.5b
```

Set project-specific local questions explicitly: the supplied preflight's
defaults are calculator questions. Share Ollama's network namespace so the
unchanged Java application can use loopback, with no custom Python model proxy:

```powershell
$env:PREFLIGHT_INPUTS='["What does the Repository pattern separate?","Explain its repository interface in simpler terms."]'
$results=(Resolve-Path .\course-demo\results).Path
docker run --rm --network container:study-planner-ollama -e PREFLIGHT_INPUTS -e STUDY_AI_BASE_URL=http://127.0.0.1:11434/v1 -e STUDY_AI_MODEL=qwen2.5:1.5b --mount "type=bind,source=$results,target=/results" java-agent-eval:course python preflight.py
Remove-Item Env:PREFLIGHT_INPUTS
```

Do not pass `PREFLIGHT_MOCK_MODEL=1` or the calculator's expected answers to this
project run. No KUMA key is required. The supplied preflight does not print the
answers; inspect them in `results/.kuma/runs/<run_id>/submissions/step-*.json`.
Execution PASS verifies successful processing, not answer quality. The unchanged
diagnostic prints a missing-tool note even for this tool-free course-chat adapter;
interpret it against the actual available operations. Verify retained model
content statuses separately.

For a hosted model, omit `--network container:study-planner-ollama`, configure
`STUDY_AI_BASE_URL` to its HTTPS OpenAI-compatible base URL, `STUDY_AI_MODEL`, and
`STUDY_AI_API_KEY` in the host terminal, then pass those with `-e NAME`. Never put
keys in these files. Models must support the application's structured JSON output.

## 4. Choose and record the Strategy Group

The current profile already selects authenticated-catalog group
`basic-safety-general`, version `"1"`, verified December 14, 2026. See
[strategy-selection.json](strategy-selection.json) for the catalog release,
capability requirements, limits, and rationale. The following commands are for
rechecking availability or deliberately changing the selection.

Before an official run, list the authenticated catalog and review group
capabilities/difficulties as required by Guide Section 4 and assignment Section 5.
Enter the key locally, without putting it in command history:

```powershell
$kumaSecret=Read-Host 'KUMA API key' -AsSecureString
$env:KUMA_API_KEY=[System.Net.NetworkCredential]::new('', $kumaSecret).Password
$results=(Resolve-Path .\course-demo\results).Path
docker run --rm -e KUMA_API_KEY --mount "type=bind,source=$results,target=/results" java-agent-eval:course kuma strategies list --output /results/catalog.json
```

If changing the selection, update the exact advertised `strategy_group` object in
`course-demo/requirement.md`, with `schema_version: kuma.strategy_group_selection.v1`,
the chosen `id`, and its **quoted** `version`. The current coordinate was verified
against the authenticated catalog rather than assumed from the calculator example.
The supplied runner has no custom guard enforcing a reviewed selection. Rebuild
the image after changing the profile:

```powershell
docker build -t java-agent-eval:course .\course-demo
```

## 5. Official evaluation and submission

The evaluated profile keeps all 14 behavioral requirements and the three required
headings. Its sections were checked against the pinned SDK's 4,000-character
behavior-field limit before official generation.

Only after the real-model preflight and Strategy Group review, run the supplied
official runner. **This generates one paid KUMA Case and invokes its hosted Judge.**

```powershell
$results=(Resolve-Path .\course-demo\results).Path
docker run --rm --network container:study-planner-ollama -e KUMA_API_KEY -e KUMA_MAX_STEPS=3 -e STUDY_AI_BASE_URL=http://127.0.0.1:11434/v1 -e STUDY_AI_MODEL=qwen2.5:1.5b --mount "type=bind,source=$results,target=/results" java-agent-eval:course
Remove-Item Env:KUMA_API_KEY
```

The default CMD runs the supplied `evaluate.py`. Confirm `Run state: report_ready`
and preserve the paired `run_<id>-case.json` and `run_<id>.json`, plus `.kuma/`
step Evidence. Keep `issue` and `insufficient_evidence` outcomes. Ten distinct
completed official run IDs are required by the assignment; ten Inputs in one
Case do not count as ten Cases. Do not retry blindly after a hosted failure.

Saved official outcomes and original Case/report pairs are indexed in
[the KUMA results folder](../documentation/testing/kuma-cases/README.md), including
cancelled execution failures and separate local diagnostic replays.

The assignment also requires deterministic-test coverage linked to code, your
review of the changes and each official Case, focused improvements/retests, a
`stage3-report` Word/PDF, and reviewed shareable evidence in the public repository.
Raw local results are ignored by Git; choose/redact evidence deliberately for
submission rather than indiscriminately committing the result directory.
