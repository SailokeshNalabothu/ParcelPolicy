# ParcelPolicy — Authoritative Specification Placeholder

> **[SPECIFICATION BLOCKED — ACTION REQUIRED]**
>
> Per **Section 3 (Source of Truth)** of the Master Engineering Prompt, the original assignment specification is authoritative. No business field names, data types, risk scoring formulas, thresholds, rejection conditions, evaluation order, or output/error schemas have been provided in the prompt or workspace.
>
> **Do not implement business logic (Phases 5, 6, 7, 9, or final `domain` fields in Phase 2) until all `[SPEC-01]` through `[SPEC-10]` placeholders below are replaced with the authoritative assignment specification.**

---

## 1. Mandatory Authoritative Contract Placeholders (`SPEC-01` – `SPEC-10`)

| Placeholder ID | Contract Area | Current Known Constraints from Master Prompt | Missing Authoritative Details Required |
| :--- | :--- | :--- | :--- |
| **`SPEC-01`** | Exact Six Required Fields | Exactly six (6) mandatory fields exist in each JSON request object. | Exact JSON key names for `<FIELD_1>` through `<FIELD_6>`. |
| **`SPEC-02`** | Field Data Types & Domain Rules | Signed 64-bit integers (`int64`) must be supported "only where required by the contract". | Exact JSON type and domain constraints (non-empty/length/pattern/enum/numeric range) for each of `<FIELD_1>`..`<FIELD_6>`. |
| **`SPEC-03`** | Optional & Unknown Fields | Six mandatory fields required. | List of any optional fields (with defaults/types), and policy for unexpected/unknown JSON keys (`REJECT` vs `IGNORE`). |
| **`SPEC-04`** | Exact Risk Scoring Formula | Standalone `RiskCalculator`; overflow-safe score accumulation; deterministic output; independent from rejection evaluation. | Exact mathematical formula, factor weights, arithmetic type (integer vs decimal), rounding rules (if any), and valid score range. |
| **`SPEC-05`** | Exact Risk Thresholds | Threshold boundary tests required. | Exact threshold value(s) and what decision or classification each threshold governs. |
| **`SPEC-06`** | Risk Threshold Comparison Operators | Exact comparison operators must be respected. | Exact comparison operator for each threshold (`<`, `<=`, `>`, `>=`, `==`). |
| **`SPEC-07`** | All Rejection Conditions | Business rejection conditions evaluated deterministically; rejection reasons preserved. | Complete enumeration of all rejection rules, exact trigger predicates, and canonical rejection reason codes/messages. |
| **`SPEC-08`** | Rejection Evaluation Order | Explicit ordered evaluator; first-match behavior *only* if required by source contract. | Exact precedence order `[Rule 1, Rule 2, ..., Rule N]`; whether evaluation short-circuits on first match or collects all matches; whether risk score is computed/emitted when rejected. |
| **`SPEC-09`** | Exact Output Schema | One output record per processed input line; approval, rejection, and error represented distinctly; valid string escaping. | Exact output serialization format (JSON object line vs delimited text), exact key names, status token strings, field ordering, and included metadata (e.g., request ID, risk score, reasons). |
| **`SPEC-10`** | Error Response Requirements | Per-line isolation; parsing, validation, and expected request errors emit an error result; no stack traces in normal output. | Exact output schema for line-level errors, error code/category taxonomy, line-number/identifier inclusion rules, message formatting, and CLI process exit codes on partial line errors vs fatal I/O errors. |

---

## 2. Parser, Protocol & Operational Edge-Case Clarifications (`SPEC-11` – `SPEC-15`)

| Placeholder ID | Area | Pending Clarification | Proposed Safe Baseline (Requires Confirmation) |
| :--- | :--- | :--- | :--- |
| **`SPEC-11`** | Flat JSON Subset & `-0` | Allowed scalar types in flat JSON objects (`string`, `int64`, `boolean`, `null`) and treatment of `-0`. | Allow JSON strings, strict `int64` integers, and `boolean` (`true`/`false`) / `null` tokens at parser level (subject to `TypeValidator` per `SPEC-02`); clarify whether `-0` is accepted as `0` or rejected by `StrictInt64Parser`. |
| **`SPEC-12`** | Unicode Surrogate Policy | Handling of `\uXXXX` surrogate code units (`\uD800`–`\uDFFF`). | Strict RFC 8259 / Unicode scalar policy: decode valid high+low surrogate pairs into supplementary code points; reject unpaired (lone) high or low surrogates with `JsonParseException` + position. |
| **`SPEC-13`** | Empty Lines & Line Endings | Handling of empty (`""`) or whitespace-only lines in `stdin`. | Accept both `\n` and `\r\n`; clarify whether empty/whitespace-only lines emit a per-line parse error (strict 1-to-1 line contract) or are ignored. |
| **`SPEC-14`** | Security & Resource Limit Defaults | Default bounds for configurable DoS protections (Section 12). | Proposed defaults (configurable): `maxLineLengthBytes = 65536` (64 KiB), `maxInputSizeBytes = unbounded (-1) or configurable cap`, `maxFieldCount = 64`, `maxStringLength = 16384`, `maxUnicodeEscapes = 4096`. Confirm acceptable defaults. |
| **`SPEC-15`** | Maven & Package Coordinates | Root Java package and Maven GAV coordinates. | Proposed: `groupId = com.parcelpolicy`, `artifactId = parcelpolicy-engine`, `version = 0.1.0-SNAPSHOT`, root package `com.parcelpolicy`. |

---

## 3. Environment & Toolchain Readiness Gaps

Verified in `c:\Users\sailo\OneDrive\Desktop\ParcelPolicy`:
1. **JDK Version Gap**: Local `java` / `JAVA_HOME` currently resolves to OpenJDK `17.0.21.1` (`C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\`). Target stack requires **Java 21**.
2. **Maven Not on PATH**: `mvn` is not currently available on `PATH` (Maven Wrapper `mvnw` or Maven installation required).
3. **Docker Not on PATH**: `docker` is not currently available on `PATH` for local container build/execution verification.
4. **Git Ready**: `git version 2.56.1.windows.2` is installed; repository initialized on branch `main` tracking `origin`.
