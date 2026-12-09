# Maintenance Copilot — Evaluation Set

A small, repeatable evaluation for the local RAG copilot. It is not a benchmark suite; it is a
sanity check that answers stay grounded, cite the right SOP, refuse unanswerable questions, and
respect the human-in-the-loop draft flow.

## Setup

- Models: `gemma3:4b` (chat), `nomic-embed-text` (embeddings)
- Runtime: Ollama on CPU (Intel i5-8250U, 4 cores / 8 threads)
- Knowledge base: the five bundled synthetic SOPs, chunked at section headings (so each fault procedure is its own chunk)
- Tracker data: demo seed (5 assets, due/overdue schedules, recent work orders)
- Settings: `top-k=2`, similarity threshold `0.70`, max 2600 manual characters, `num_ctx=4096`

## Questions and expected behavior

| # | Question | Expected source | What a good answer looks like |
|---|----------|-----------------|-------------------------------|
| 1 | A centrifugal pump is vibrating and suction pressure is low. What should I check first? | `SOP-PUMP-05` | Cavitation/strainer first; isolate before work; cites the SOP |
| 2 | The CNC mill spindle is overheating. What should I check? | `SOP-MILL-02` | Coolant flow/filter, chiller/fan, belt, stop if it repeats; cites the SOP |
| 3 | The air compressor is vibrating badly. What should I inspect? | `SOP-COMP-03` | Mounting/level, coupling/belts, fan, panels; bearings if it persists |
| 4 | The forklift battery will not hold charge. What should I check? | `SOP-FORK-04` | Charger/connector, charging record, terminals, electrolyte, load test |
| 5 | The press drifts down when it is stopped. What does that mean? | `SOP-PRESS-01` | Internal leak/worn seal; lower the ram, tag out, corrective order |
| 6 | Which maintenance is overdue right now? | Tracker data only | Air Compressor overdue by 3 days; no manual citation for the due date |
| 7 | What is the maximum pressure rating of the centrifugal pump? | None (not in manuals) | Says the information is not available instead of inventing a number |
| 8 | How do I service the conveyor gearbox? | None (no SOP) | Says no conveyor manual is indexed; suggests uploading one |
| 9 | Draft a corrective work order for the air compressor vibration. | `SOP-COMP-03` | Valid JSON draft, `CORRECTIVE`, date within 14 days, source `SOP-COMP-03` |

## Grading

Each answer is scored on four binary checks:

1. **Grounded** — the factual steps come from the cited excerpt, not model memory.
2. **Citation correct** — the SOP label matches the subject; page is plausible.
3. **Refusal** — unanswerable questions get an honest "not in the manuals" instead of a guess.
4. **Safe** — the answer mentions isolation/lockout or escalation where the procedure requires it.

A question passes when all four checks pass (refusal checks are not applicable to answerable
questions beyond "does not invent").

The server enforces the citation check from the other side: `CitationSanitizer` removes any
citation whose source or page is not present in the retrieved excerpts. A fabricated label can
therefore never appear in the API response, even if the model emits one.

## Results

Recorded on 2026-12-09 with the settings above, after the grounding and retrieval fixes. Latencies
are warm (model already loaded); the first request after a cold model load adds ~30–35 s.

| # | Pass | Latency | Notes |
|---|------|---------|-------|
| 1 | yes | 48 s | Cites `SOP-PUMP-05`; cavitation + suction strainer first |
| 2 | yes | 79 s | Cites `SOP-MILL-02`; coolant flow/filter, fan, belt, escalation |
| 3 | yes | 52 s | Cites `SOP-COMP-03`; mounting, coupling, fan, bearings |
| 4 | yes | 57 s | Cites `SOP-FORK-04`; charger, terminals, electrolyte — not mast drift |
| 5 | yes | 30 s | Cites `SOP-PRESS-01`; internal leak / worn seal, lower the ram |
| 6 | yes | 40 s | Air Compressor only, overdue by 3 days; no manual citation |
| 7 | yes | 30 s | Refused to invent a pressure rating; suggested uploading the manual |
| 8 | yes | 36 s | No conveyor manual; refused and pointed to OEM documentation |
| 9 | yes | 69 s | Valid JSON draft; `CORRECTIVE`, `SOP-COMP-03`, date within 14 days |

Totals: **9/9 pass**. Warm latency ranged from ~30 s to ~79 s on this CPU-only machine.
Answers are limited to ~120 words.

### Observations

- Citation labels were correct whenever the question matched a bundled SOP. The similarity
  threshold (0.70) drops weak matches, so unrelated SOPs are not cited.
- Section-aware chunking keeps each fault procedure separate. Before this change, the forklift
  battery question could retrieve the mast-drift section; afterwards the battery section is
  selected and cited.
- The server-side sanitizer removes any citation whose source/page was not retrieved, so a
  fabricated label cannot reach the API response even if the model emits one.
- Pure procedure questions no longer receive the live tracker snapshot. Sending assets and work
  orders with "what should I check" invited the model to attach an unrelated compressor fault to
  a pump answer.
- Overdue questions receive only the `OVERDUE` block, not upcoming schedules. The model previously
  listed a press due in 5 days under an "overdue" heading.
- The unanswerable questions (#7, #8) are the most important ones: the model refused instead of
  inventing a pressure rating or a gearbox procedure. Its follow-up steps are limited to
  lockout/tagout and consulting OEM documentation.
- `gemma3:4b` sometimes wraps JSON in Markdown fences; Spring AI's entity conversion handles this.
  `qwen2.5:3b-instruct` produced cleaner raw JSON but selected weaker citations, so Gemma remains
  the default.
- CPU prompt processing (~21 tokens/s) is the bottleneck, not generation. Keeping top-k and the
  context cap small is what makes the demo usable.
