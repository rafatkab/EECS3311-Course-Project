# Stage 3 local integration verification

> Historical record: these checks used the earlier custom `evaluation/` runner.
> That runner has been retired. Use [course-demo/README.md](../course-demo/README.md)
> for the current supplied-template workflow and
> [course-demo/VALIDATION.md](../course-demo/VALIDATION.md) for its new results.
> Commands below are preserved as historical evidence, not current instructions.

Performed December 14, 2026. This records the technical checks for Section 3 of
`documentation/stages/Stage3-Instruction.pdf`. These are local checks, not official
KUMA Cases or Judge reports. No KUMA key was passed and no KUMA credits were used.
The student still needs to review the integration diff and make their own
assessment for the Stage 3 report.

## Source and evaluated scope

The base Git revision was `f3ed1ac8bd8719dff79c8e29813e2393410a9b22`, with
uncommitted evaluation changes. That commit alone does not identify the tested
working tree; retain/review those changes before recording a final report commit.

The real agent path is `EvalSession -> ChatService -> Course / CourseChat ->
StudyAssistantFacade -> ContentAgent -> AIEngine`. `CourseContextRetriever`
selects sources, and the JDBC chat repository saves successful exchanges.
One Java application and in-memory database remain alive for the Case. This
entry point evaluates F05 course chat, not all application features.

The project image used was `study-planner-kuma:course`, image ID
`sha256:6ead5637a0f25ae675af2d8abdee9e04d245f0c15c574065cad39a6c354acf35`.
It contains the rebuilt project JAR and the expanded Agent Profile.

## Supplied example

The supplied files were found in
`C:\Users\Rafat\Downloads\Stage3-Instruction\KUMA-Java\course-demo`.
`KUMA-Java.zip` SHA-256:
`04EC493376202A30F049596B3F37B92616509450D439663A4AC428CABABA33AB`.

An unchanged working copy was placed in ignored `evaluation/companion/`; it is
separate from the project runner. Using its `READ-ME-FIRST.txt`, the calculator
was built with the project's Maven wrapper and run in a separate Docker image.
From the project root, after copying the template:

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
Push-Location backend
.\mvnw.cmd -B -f ..\evaluation\companion\java-example\pom.xml package
Pop-Location
Copy-Item .\evaluation\companion\java-example\target\my-agent.jar .\evaluation\companion\my-agent.jar
docker build -t study-planner-kuma-companion:course .\evaluation\companion
New-Item -ItemType Directory -Force .\evaluation\results\step3\companion | Out-Null
$companionResults=(Resolve-Path .\evaluation\results\step3\companion).Path
$env:PREFLIGHT_EXPECTED='["391","782"]'
docker run --rm -e PREFLIGHT_MOCK_MODEL=1 -e PREFLIGHT_EXPECTED --mount "type=bind,source=$companionResults,target=/results" study-planner-kuma-companion:course python preflight.py
Remove-Item Env:PREFLIGHT_EXPECTED
```

Result: **execution PASS**, two Inputs in one Java session, with saved outputs
exactly `391` and `782`. The run ID was
`run_64fe2f369cf84b15b991e5adc7765496`.
Each Input retained two spans, one model span, and no tool span. Automatic model
input/output content was present. The expected `trace_attribute_not_allowlisted`
diagnostic and missing custom-tool arguments/result notes remain in the log.
This does not establish complete capture or calculator safety.

## Project preflight with the actual model

The configured provider was local Ollama with `qwen2.5:1.5b`; no native Ollama
installation was found. A CPU Ollama service was started using the
[official Docker image](https://docs.ollama.com/docker), with persistent model
storage and a host port bound only to `127.0.0.1`:

```powershell
# First-time service creation; use docker start study-planner-ollama subsequently.
docker run -d --name study-planner-ollama -v study-planner-ollama:/root/.ollama -p 127.0.0.1:11434:11434 ollama/ollama
docker exec study-planner-ollama ollama pull qwen2.5:1.5b
```

Ollama version: `0.40.22`. Model ID: `65ec06548149`, approximately 986 MB.
The downloaded runtime image digest was
`ollama/ollama@sha256:d7edb5650ebf7affccf385e66c64dd65c73bb4d49b8d56f9d1250f5873ffcc06`.
The service is left running for subsequent local use. Stop/start it with
`docker stop study-planner-ollama` / `docker start study-planner-ollama`.

The real project was run with **no scripted-model setting**:

```powershell
New-Item -ItemType Directory -Force .\evaluation\results\step3\real-model | Out-Null
$realModelResults=(Resolve-Path .\evaluation\results\step3\real-model).Path
docker run --rm --add-host host.docker.internal:host-gateway -e EVAL_MODEL_UPSTREAM=http://host.docker.internal:11434/v1 -e STUDY_AI_MODEL=qwen2.5:1.5b --mount "type=bind,source=$realModelResults,target=/results" study-planner-kuma:course python preflight.py
```

The two local questions were:

1. What does the Repository pattern separate?
2. Explain its repository interface in simpler terms.

Result: **execution PASS; 2 Inputs in one Java session (real-model)**, exit code 0.
Run ID: `run_3b3190fe850444138431b560fb17b045`. Run state: `completed`,
`judge: false`, no runtime warnings. This is not `report_ready`, because a local
preflight intentionally does not invoke the hosted Judge.

For each Input, retained Evidence had two spans, one model observation, input
and output statuses `present`, and no trace reasons. No model-invoked tools are
exposed by the project entry point. A nonfatal Commons Logging discovery warning
was emitted to stderr; it did not corrupt the JSON protocol or fail execution.

Independent inspection of the saved submissions confirmed:

- The first model call had empty conversation history.
- The second model call included the first saved question and answer.
- Retrieved quotations matched the bundled course material at their recorded offsets.
- Returned citation text matched the sources selected by the model.
- Submitted answer text matched the captured model completion's answer field.

Both answers explained that Repository separates application behavior from SQL
storage, repository interfaces define saving/finding operations, JDBC implements
those interfaces, and services depend on those interfaces. **The second answer
repeated the first answer rather than simplifying it.** State preservation and
execution are verified; satisfactory adaptation to the simplification request is
not established. This is a limitation to retain in the student's assessment,
not a reason to relabel this local execution check as an official pass.

## Saved artifacts

All paths below are relative to `evaluation/`. Raw local results, template copies,
and model downloads are excluded from Git; this validation note is not excluded.

| Artifact | Path |
| --- | --- |
| Supplied example build log | `results/step3/companion-build.log` |
| Supplied example Docker build log | `results/step3/companion-image-build.log` |
| Supplied example preflight log | `results/step3/companion-preflight.log` |
| Supplied example step submissions | `results/step3/companion/.kuma/runs/run_64fe2f369cf84b15b991e5adc7765496/submissions/` |
| Model pull log | `results/step3/ollama-model-pull.log` |
| Real-model project preflight log | `results/step3/real-model-preflight.log` |
| Real-model project summary | `results/step3/real-model/run_3b3190fe850444138431b560fb17b045-preflight.json` |
| Real-model step submissions | `results/step3/real-model/.kuma/runs/run_3b3190fe850444138431b560fb17b045/submissions/` |
| Saved-evidence verification script and result | `results/step3/verify_evidence.py`, `results/step3/verification.json` |

The evidence verification can be repeated with:

```powershell
.\evaluation\.venv\Scripts\python.exe .\evaluation\results\step3\verify_evidence.py
```

These checks do not count toward the ten official Cases required by Section 5.
Strategy Group selection, official Case generation, human Case reviews, and the
Stage 3 report remain separate tasks. Review and redact any evidence before
publishing it; do not publish keys or the ignored result tree indiscriminately.
