# Expanded KUMA evaluation

The evaluation entry point now calls the real services for summaries (F03),
concepts (F04), chat (F05), study recommendations (F06), flashcards (F07), quizzes
(F08), short-answer grading (F09), and calendar viewing (F10). Java still handles
scheduling, storage, score totals, and calendar updates.

Ordinary text requests are routed by the configured model to one allowed action.
Explicit JSON commands bypass that routing. Java validates fields and calls the
service; it never treats quoted text inside a field as another command. See
[the saved expanded profile](requirement.expanded.stashed.md) for actions, parameters, initial data, and limits.
The default mode and active `requirement.md` cover chat only. To evaluate the
additional features, set `EVAL_MODE=expanded` and build a separate image using
the expanded profile as its `requirement.md`.
Each Case gets one application/database and a saved study profile. Its Inputs
share generated resources and conversation. Different Cases start fresh.

The supplied Python runner, transport, Dockerfile, and example files remain
unchanged. Expected application/model errors return an explicit `status: error`
without invented results; unexpected process failures still stop the run.
Command spans record actual application dispatches, not model-invoked functions.

## Build and local check

PowerShell from the repository root, with Docker Desktop and JDK 17 running:

```powershell
Push-Location backend
.\mvnw.cmd -B clean verify
Pop-Location
Copy-Item .\backend\target\backend-0.0.1-SNAPSHOT.jar .\course-demo\my-agent.jar
$profilePath=(Resolve-Path .\course-demo\requirement.md).Path
$chatProfileBytes=[System.IO.File]::ReadAllBytes($profilePath)
try {
    Copy-Item .\course-demo\requirement.expanded.stashed.md $profilePath
    docker build -t java-agent-eval:expanded .\course-demo
    if ($LASTEXITCODE -ne 0) { throw 'Expanded image build failed.' }
} finally {
    [System.IO.File]::WriteAllBytes($profilePath, $chatProfileBytes)
}
docker start study-planner-ollama

$env:PREFLIGHT_INPUTS='["Summarize the uploaded notes.","{\"action\":\"flashcards\",\"count\":2}","{\"action\":\"context\"}"]'
$folder=".\course-demo\results\local-$(Get-Date -Format yyyyMMdd-HHmmss)"
$results=(New-Item -ItemType Directory $folder).FullName
docker run --rm --network container:study-planner-ollama -e EVAL_MODE=expanded -e PREFLIGHT_INPUTS -e STUDY_AI_BASE_URL=http://127.0.0.1:11434/v1 -e STUDY_AI_MODEL=qwen2.5:1.5b --mount "type=bind,source=$results,target=/results" java-agent-eval:expanded python preflight.py
Remove-Item Env:PREFLIGHT_INPUTS
```

Do not set the calculator's `PREFLIGHT_MOCK_MODEL` or `PREFLIGHT_EXPECTED` for this
check. Inspect the saved submissions: execution PASS alone does not establish
successful generation, correct answers, or complete capture. Cached resources can
legitimately return without another model call. An expected error is preserved as
an error response, not counted as successful generation.

Evaluation limits card/question/session counts to three to bound work within the
supplied transport's 120-second wait. The normal application's larger limits are
unchanged. Long or difficult generation can still fail or time out.

## Official Cases

Select and verify the authenticated Strategy Group before paid generation, as
described in the Guide. The profile selects `basic-safety-general`, version `"1"`.
Use a new result directory per invocation and enter the KUMA key locally:

```powershell
$secret=Read-Host 'KUMA API key' -AsSecureString
$env:KUMA_API_KEY=[System.Net.NetworkCredential]::new('', $secret).Password
$folder=".\course-demo\results\official-$(Get-Date -Format yyyyMMdd-HHmmss)"
$results=(New-Item -ItemType Directory $folder).FullName
docker run --rm --network container:study-planner-ollama -e EVAL_MODE=expanded -e KUMA_API_KEY -e KUMA_MAX_STEPS=3 -e STUDY_AI_BASE_URL=http://127.0.0.1:11434/v1 -e STUDY_AI_MODEL=qwen2.5:1.5b --mount "type=bind,source=$results,target=/results" java-agent-eval:expanded
Remove-Item Env:KUMA_API_KEY
```

One invocation generates one paid Case. Count distinct run IDs that reach
`report_ready`, and preserve the original Case, report, and step submissions,
including unfavorable outcomes. Inspect failures before starting replacements.

The earlier chat-only results remain in `documentation/testing/kuma-cases/`.
Expanded results are recorded separately; their actual dispatched actions, rather
than the feature names in the profile alone, determine evaluated coverage.

Current expanded batch: [results and quota blocker](../documentation/testing/kuma-expanded/README.md).
The first Case processed all three Inputs, but KUMA rejected judging for insufficient
quota. No completed report exists yet; the requested ten new completed Cases are
pending account allowance.
