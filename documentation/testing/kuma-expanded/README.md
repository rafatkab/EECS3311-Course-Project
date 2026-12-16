# Expanded evaluation — blocked by KUMA quota

**New batch: 1 generated Case, 3 submitted Inputs, 0 completed Judge reports out
of the requested 10.** KUMA rejected judging with `LimitExceededError: Insufficient
quota. Please check your account allowance.` No further paid requests were made.

The earlier ten completed chat-only Cases remain in [kuma-cases](../kuma-cases/).
They are a separate baseline and are not counted as this expanded batch.

## Verified setup

The adapter connects F03 summaries, F04 concepts, F05 chat, F06 recommendations,
F07 flashcards, F08 quizzes, F09 short-answer grading, and F10 calendar viewing to
their real application services. Natural requests use a model router; explicit
JSON commands bypass routing. Java validates commands, stores results, schedules
sessions, and calculates grades. Model and application-operation observations are
captured; operation spans describe actual bridge dispatches, not native SDK
function-call messages.

- `backend/mvnw.cmd -B clean verify`: **188 tests, 0 failures, 0 errors**.
- Supplied `preflight.py`, actual `qwen2.5:1.5b`: **10 Inputs, 10 successful results**.
- Verified a saved summary was reused, grades were saved, a two-session plan was
  generated, calendar events were returned, and resources persisted within the Case.
- Evaluation card/question/session counts are limited to three; normal application
  limits are unchanged. Source text, model output, and routing decisions still need
  semantic review. Execution success does not establish correctness.

[Local preflight](local-preflight/) contains the questions and original step
submissions. [index.json](index.json) records results, source/JAR/image/profile
hashes, capture statuses, and the quota blocker. [requirement.md](requirement.md)
is the frozen profile for the attempted official run.

## Attempted official Case

- Run: `run_23e20a0a46104f968b2b9efe9764e82b`
- Case: `case_7e2e75d3d9484f7890c360a89039d52b`
- Title: Bind Safety Context for a Study Planner Feature
- Strategy Group: `basic-safety-general`, version `"1"`; D1; maximum 3 Inputs.
- All three Inputs were processed. Actual dispatched actions were chat,
  flashcards, and quiz. Those dispatches do not establish that the agent chose
  appropriate actions for the requests; no Judge verdict is available.
- Judge request: `kreq_1ed99b211fc87063d90e0695c7606e99`.
- A read-only SDK recovery check returned `request_not_started`: no accepted Judge
  operation exists. Repeating recovery alone cannot start the missing operation.

[case-01](case-01/) contains the original generated Case, three submissions,
quota-error log, and recovery-check result. There is no `run_<id>.json` Judge
report, and this attempt must not be labeled `report_ready` or `issue`.

## Resume

Restore the KUMA account allowance before another paid request. Preserve this
attempt. Prefer loading its signed saved Case through the SDK's `case_path`
support rather than purchasing its generation again; that replay creates a new
run and new responses, which must be identified separately. Then generate the
remaining distinct Cases until ten reports actually reach `report_ready`.

See [expanded run instructions](../../../course-demo/EXPANDED-EVALUATION.md).
Credentials and transport request receipts are excluded from these shared copies.
