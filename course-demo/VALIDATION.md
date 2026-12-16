# Review against the supplied Stage 3 instructions

Reviewed December 14, 2026 against the complete
[Stage3-Instruction.pdf](../documentation/stages/Stage3-Instruction.pdf),
[KUMA-Guide.pdf](KUMA-Guide.pdf), [READ-ME-FIRST.txt](READ-ME-FIRST.txt), and
[java-example/README.md](java-example/README.md). This supersedes the earlier
custom-runner setup documented under `evaluation/`.

## Corrections made

| Earlier change | Finding and correction |
| --- | --- |
| Custom `evaluation/evaluate.py` | Unnecessary replacement of the supplied official runner. Removed it and use the supplied `course-demo/evaluate.py` unchanged. No official evaluation has been performed with either runner. |
| Custom Python session transport, preflight, and scripted model | Removed the duplicates. The supplied `java_session.py`, `preflight.py`, and calculator-only `local_model.py` remain unchanged. Project questions are passed through `PREFLIGHT_INPUTS`, and the project uses its real model. |
| Separate Dockerfile and Python model proxy | Removed both. The supplied Dockerfile already supports Java 17 and the self-contained project JAR. The preflight shares the existing Ollama container's network namespace and uses loopback directly. |
| `evaluation/workspace/requirement.md` | Moved the project profile to the supplied `course-demo/requirement.md`. It retains BR-01 through BR-14 and accurate initial state, capabilities, and limits. Removed the old runner's custom Strategy Group guard claim. |
| Parallel setup instructions | The root README now points to `course-demo/README.md`. The old validation note is marked historical. Existing old results, copied companion files, virtual environment, and JAR remain locally for provenance; their runners have been removed. |
| Java JSON stdout | Made UTF-8 explicit rather than depending on the host's default encoding. Verified a non-ASCII response ID round-trips correctly. |
| Trace-export failure handling | Retained targeted capture for the custom JDK HTTP client, but explicitly check flush success and convert exporter exceptions to a truthful false export flag rather than a failed successful answer. Added tests for fresh leases, rejection, and missing settings. |

**Supplied-file integrity:** all 14 files in
[template-manifest.json](template-manifest.json) were compared byte-for-byte with
the original `KUMA-Java.zip`. They are unchanged, including the runners,
Dockerfile, build allowlist, calculator sources, and supplied READMEs. The original
ZIP's SHA-256 is
`04EC493376202A30F049596B3F37B92616509450D439663A4AC428CABABA33AB`.
The calculator profile is the intended editable template file and has been
replaced by the project profile, as instructed.

## Project adaptations that remain necessary

- `BackendApplication` recognizes the exact `--eval-session` launch and otherwise
  uses its normal Spring Boot startup.
- `EvalSession` adapts the supplied `EvalMain` pattern to the existing real
  `ChatService` and facade. Application/course/history state is outside the Input
  loop. Responses use matching IDs, actual answers, and actual export flags;
  diagnostics use stderr. EOF closes the application; execution failure exits nonzero.
- The non-web session uses a fresh in-memory H2 database and a public course
  fixture embedded in the JAR. It does not open the normal file database or local
  settings. The web security configuration is restricted to web applications so
  the non-web entry point does not require an HTTP security builder or login.
- `AIEngine` uses a custom JDK HTTP client, so the supplied official OpenAI SDK
  wrapper cannot wrap it. The Guide, Section 3, permits a targeted supplement for
  this case. `EvalTrace` captures the actual messages sent and completion received
  using an Input-owned OTel provider and exporter. The normal application does not
  enable this capture or register a new global OTel provider.
- Maven includes the required pinned OTel SDK/exporter, aligns their transitive
  versions, and explicitly identifies the executable main class. No OpenAI SDK
  was added to the project solely to imitate the calculator.
- The optional `setup.ps1` only builds Java, copies the JAR, and builds the supplied
  Dockerfile. It is a documented project helper, not a replacement evaluation runner.

## Repeated local checks using the supplied template

Commands are in [README.md](README.md). Logs and submissions are under
`course-demo/results/revalidation/`, ignored by Git. No hosted Case or Judge
request was made; neither local run counts toward the required ten official Cases.

| Check | Observed result | Evidence relative to `course-demo/` |
| --- | --- | --- |
| Supplied calculator build | Maven build succeeded without source changes. | `results/revalidation/example-build.log` |
| Supplied calculator Docker preflight | PASS, two Inputs in one JVM; outputs exactly `391`, then `782`. | `results/revalidation/example-preflight.log`; run `run_6a27c063b9a44126b0d4db3837234aa7` |
| Backend tests and executable build | 157 tests, zero failures/errors/skips; executable JAR rebuilt and copied to `my-agent.jar`. The earlier suite had 154 tests; three evaluation-export tests were added. | `results/revalidation/project-build.log`; `backend/target/surefire-reports/` from repository root |
| Pinned KUMA installation inside project image | `Local check: PASS`, `Score: 100/100`. | `results/revalidation/installation-check.log` |
| Real-project supplied Docker preflight | PASS, two Inputs in one JVM using actual `qwen2.5:1.5b`, no model fixture or custom proxy. | `results/revalidation/project-preflight.log`; run `run_3518faeb59b7452c8858a6b7df61d858` |
| Retained model evidence and history | Both model input/output bodies present for both Inputs; second call includes the first exchange; citations match source text/offsets; no retained trace reasons. | `results/revalidation/verification.json`; `.kuma/runs/<run_id>/submissions/step-*.json` inside the same revalidation folder |
| Protocol and failure checks | Matching IDs, UTF-8, JSON-only stdout, zero exit on EOF, false export flags without capture, continued processing, and nonzero exit for malformed JSON all verified. | `results/revalidation/protocol-check.json` |
| Normal application interface | Backend started without `--eval-session`, health UP, authenticated CLI created a temporary course, uploaded notes, and received a model answer with citations. Used a temporary in-memory DB and fresh temporary credentials; stopped only the owned backend process afterward. | `results/revalidation/normal-interface-check.json`, `normal-interface-server.log` |

The project image is `java-agent-eval:course`. `my-agent.jar` at the end of the
checks is the **project** JAR, not the calculator JAR. The separate
`java-agent-eval:example` image remains available for the supplied calculator.
The model service `study-planner-ollama` remains running with local-only host port
11434 and its existing persistent model volume.

The offline inspection script in `results/revalidation/inspect_results.py`
verified the template against the original ZIP, examined the actual saved KUMA
submissions, and saved `verification.json`. It is an evidence-inspection helper
under ignored results, not a replacement runner. The standalone protocol and
normal-interface checks are saved beside it for reproducibility. Raw results
were not edited to remove unfavorable output or diagnostics.

## Actual project answers and interpretation

The supplied preflight was run with these local Inputs:

1. `What does the Repository pattern separate?`
2. `Explain its repository interface in simpler terms.`

Its first saved answer was:

> The Repository pattern separates application behavior from SQL storage details.

Its second saved answer was:

> The Repository pattern is used to separate application logic from database storage details. It describes how to save and find domain objects. A concrete implementation of the interface uses the underlying storage (e.g., JDBC) to perform these operations.

Both also included source quotations constructed by the application. The saved
model request proves that the follow-up received the previous question and answer;
it is not inferred merely from two successful responses. Unlike the earlier run,
this follow-up did not repeat the first answer verbatim. No model prompt was
changed to obtain this result, and generation can vary; it is not evidence of a
fixed general simplification defect.

The separate normal CLI baseline returned a longer answer with additional design
pattern discussion and general statements about maintainability. Its successful
execution and source references do not establish perfect relevance or grounding
for every sentence. Inspect its saved answer when forming a behavioral assessment.
That baseline was recorded during this re-review, not before the original integration.

The unchanged diagnostic reports missing tool arguments/results in both project
Inputs. This entry point exposes no model-invoked tools, so no such observations
are expected. Preserve the note and explain it; do not fabricate tool spans.
The supplied calculator also retains `trace_attribute_not_allowlisted` and no
custom multiplication-tool span, as its supplied README describes. Neither
execution PASS nor export success certifies complete capture, safety, or correctness.

## Remaining assignment work

The technical integration and actual-model checks for Section 3 have now been
repeated using the supplied template. The student must review the explanation,
diff, commands, and actual results themselves. This re-review cannot retroactively
establish that the required human review happened before the original code changes.

Section 4 has since been completed in
[the deterministic test report](../documentation/testing/stage3-step4.md), with
178 passing cases in a clean full build, test-to-code mapping, and preserved
before/after evidence for a corrected DST scheduling defect. The 157-case results
above remain the historical Section 3 check. Include the separate Word test
section in the final report and record the final committed revision.

After the template correction, the authenticated Strategy Group catalog was
successfully queried using the user's locally stored key without displaying it.
`basic-safety-general`, version `"1"`, was verified available and recorded in the
profile. It requires no additional capabilities and supports the current text-only
interface. [strategy-selection.json](strategy-selection.json) records the exact
catalog release, limits, and selection rationale. The image was rebuilt with that
profile. The catalog lookup did not generate or judge an official Case.

Official Case/report pairs, run IDs, actual Input counts, original Judge outcomes,
and selected step submissions are now saved in
[the KUMA results folder](../documentation/testing/kuma-cases/README.md).
Its index records completed runs, retained execution failures, local diagnostic
replays, and the frozen image/JAR/profile hashes. The supplied runner, transport,
and agent behavior were kept unchanged during these runs.

Ten numbered Codex-assisted assessments are now in
[the Case analyses](../documentation/testing/kuma-cases/analyses.md) and the Google
Doc. The student's review of those judgments, focused improvements and separate retests,
the final `stage3-report` Word/PDF, and the GitHub submission remain. This adapter
evaluates only F05. It cannot establish whole-application behavior or web
authentication/CSRF through this non-web session. The profile documents that
boundary; some generated requests exceed it and need capability-fit review.

## Expanded adapter (December 15, 2026)

The later adapter connects the other AI features through their actual services,
with model-based routing for ordinary requests and validated JSON commands.
See [current instructions](EXPANDED-EVALUATION.md) and
[expanded evidence](../documentation/testing/kuma-expanded/README.md).
The full build passed 188 tests. A ten-Input real-model preflight returned ten
successful results, including saved grading, planning, and calendar state.

The first new official Case processed three Inputs, but hosted judging was
rejected for insufficient KUMA quota. Read-only recovery confirmed no accepted
Judge operation. The new batch has zero completed reports out of ten requested;
it remains blocked by account allowance. The original ten chat-only Cases and
their analyses are preserved as a separate baseline.
