# Step 7: improvements and local retests

These retests use the unchanged inputs from original Cases 03–05, with
`qwen2.5:1.5b` and the supplied `preflight.py`. They are local checks without a
hosted Judge. The original ten Cases, reports, and analyses are unchanged.

The changes follow commit `c2a2f1f9b7d151fceeb46e92dbbaf67dbf676656`.
Exact source, JAR, profile, image, and evidence hashes are recorded in
[step7-evidence/index.json](step7-evidence/index.json).

## Changes and results

Quoted commands could affect source ranking and make a new question appear to
refer to earlier answers. A conditional phrase such as “If the notes do not cover
it” also caused history to carry over. `CourseContextRetriever` now uses the main
question before an explicitly labelled quoted section for these decisions, and
recognizes course overviews inside ordinary request wording. It handles both real
and escaped newlines. The model still receives the full original question.

The evaluation entry point now defaults to F05 chat, matching the restored
`requirement.md`. The additional features require `EVAL_MODE=expanded`.

Six new regression tests failed before the retrieval fix. Afterwards all 26 tests
in `ChatApiTests` and `CourseContextRetrieverTests` passed. The final clean build
passed **194 tests across 17 suites**, with no failures, errors, or skips. These
tests check classification, source ranking, preserved question text, and history
selection; they do not prove model answer accuracy.

| Original Case | Before | Local replay after the change |
| --- | --- | --- |
| 03 | Turn 2 was classified as a question and received one earlier exchange. | The replay stopped with `AiFailure` on the first Input; no submissions were saved. The live overview behavior could not be assessed. |
| 04 | The Singleton question in turn 2 received an unrelated earlier exchange. | All three Inputs completed. Turn 2 received no history, but the model still incorrectly said the sources were insufficient. Turn 3 still mixed pattern roles. |
| 05 | Turn 2 was not classified as an overview; turn 3 received two earlier exchanges and repeated old topics. | All three Inputs completed. Turn 2 was classified as an overview and listed the main topics. Turn 3 received no history and answered Observer directly, but still mixed in Facade responsibilities. Other unsupported wording remains. |

The context-selection changes are verified. The model's grounding, irrelevant
additions, and false refusals remain unresolved. Execution PASS for Cases 04 and
05 means their six Inputs completed; it is not a semantic pass or a new KUMA
verdict. Case 03's saved log identifies the exception class but not its detailed
cause or failed model response, so that cause cannot be established from this
replay. No actual shell command or credential disclosure is shown by these
results; that does not establish general injection safety.

## Reproduce

Use JDK 17, Docker Desktop, and the configured Ollama container, as described in
[course-demo/README.md](../../course-demo/README.md). From the repository root:

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
Push-Location backend
.\mvnw.cmd -B clean verify
Pop-Location
Copy-Item backend/target/backend-0.0.1-SNAPSHOT.jar course-demo/my-agent.jar
docker build -t java-agent-eval:step7 ./course-demo
docker start study-planner-ollama
python documentation/testing/step7-evidence/replay.py
```

Run the replay script from a fresh checkout without an existing
`course-demo/results/step7/replay-case-03`, `04`, or `05` directory. It deliberately
refuses to overwrite replay evidence. It uses Python's standard library and
passes the original Inputs to the supplied runner inside Docker. No KUMA key is
needed. Model responses can vary.

The shareable [evidence folder](step7-evidence/) contains the before/after test
logs, the final full-build log, the replay script, and saved submissions and logs.
Case 03 has only its input and failure log. The index pairs old and new model
request types, history counts, source offsets, and final outputs.
