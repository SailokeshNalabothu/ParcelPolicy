# ParcelPolicy — Phase 1 Requirements Traceability Matrix, Test Strategy & Implementation Plan

> **Phase**: Phase 1 (Specification Analysis and Architecture)
> **Authoritative Spec Status**: Pending `[SPEC-01]` – `[SPEC-15]` in [SPECIFICATION_PLACEHOLDER.md](file:///c:/Users/sailo/OneDrive/Desktop/ParcelPolicy/SPECIFICATION_PLACEHOLDER.md).

---

## 1. Requirements Traceability Matrix (RTM)

| Req ID | Prompt Section | Requirement | Target Package / Artifact | Spec Status | Planned Verification |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `REQ-ARCH-01` | §1, §4 | Deterministic modular monolith; 9 isolated packages; 9-stage pipeline | All packages | Defined | Architecture review & E2E tests |
| `REQ-ARCH-02` | §2 | Java 21, Maven, JUnit 5, AssertJ, jqwik, Docker, GitHub Actions, Git | `pom.xml`, `Dockerfile`, `.github/workflows/ci.yml` | Env Gap (Java 17 on PATH; no `mvn`/`docker`) | Local & CI verification |
| `REQ-ARCH-03` | §2 | Prohibit Jackson, Gson, or third-party JSON parsers | `parser`, `output`, `pom.xml` | Defined | Maven Enforcer banned-dependencies |
| `REQ-PARSE-01` | §5 | Cursor-based flat JSON object parser; reject nested `{}` / `[]` | `parser` | `[SPEC-11]` | Parser unit & adversarial tests |
| `REQ-PARSE-02` | §5 | Validate `{}` delimiters, `:`, `,`, double-quoted strings, RFC 8259 whitespace | `parser` | Defined | Parameterized syntax suite |
| `REQ-PARSE-03` | §5 | Reject duplicate keys (including escape-canonicalized duplicates) | `parser` | Defined | Duplicate-key suite |
| `REQ-PARSE-04` | §5 | Validate escapes (`\" \\ \/ \b \f \n \r \t \uXXXX`), reject unescaped `0x00–0x1F` | `parser` | Defined | String-escape parameterized suite |
| `REQ-PARSE-05` | §5 | Validate `\uXXXX` and handle surrogate pairs per Unicode policy | `parser` | `[SPEC-12]` | Unicode & surrogate suite |
| `REQ-PARSE-06` | §5 | Reject trailing garbage & incomplete input; position-aware exceptions; no repair | `parser`, `errors` | Defined | Truncation & trailing-token suite |
| `REQ-INT-01` | §6 | Overflow-safe signed 64-bit integer parsing (`Long.MIN_VALUE`..`Long.MAX_VALUE`) | `parser` | `[SPEC-11]` (`-0`) | Exhaustive boundary + jqwik oracle |
| `REQ-INT-02` | §6 | Reject out-of-range ints, malformed signs, leading zeros, decimals, exponents | `parser` | Defined | Parameterized numeric suite |
| `REQ-VAL-01` | §3, §7 | Separate syntax, structural, presence, type, and domain validation for 6 fields | `validation`, `domain` | `[SPEC-01..03]` | Validation suite |
| `REQ-VAL-02` | §7 | Immutable typed request model created only after validation | `domain` | `[SPEC-01..02]` | Unit & immutability tests |
| `REQ-RISK-01` | §3, §8 | Standalone deterministic `RiskCalculator`, exact formula & overflow prevention | `risk` | `[SPEC-04..06]` | Formula & threshold boundary suite |
| `REQ-RULE-01` | §3, §9 | Explicit ordered rejection evaluation; preserve reasons; deterministic precedence | `rules` | `[SPEC-07..08]` | Precedence & overlap test matrix |
| `REQ-ISO-01` | §1, §10 | Per-line fault isolation; continue on errors; no state leakage; preserve order | `app`, `errors` | `[SPEC-13]` | Fault-isolation & jqwik stream tests |
| `REQ-OUT-01` | §3, §11 | One output record per line; distinct approval/rejection/error; escaped output | `output` | `[SPEC-09..10]` | Output contract & escaper tests |
| `REQ-OUT-02` | §11, §12 | Machine-readable `stdout` vs `stderr` diagnostics; no stack traces or raw values | `output`, `errors` | `[SPEC-10]` | Stream capture & log audit tests |
| `REQ-SEC-01` | §12 | Configurable limits: line length, input size, fields, string length, Unicode | `config`, `app`, `parser` | `[SPEC-14]` | Resource-limit & drain-recovery tests |
| `REQ-PERF-01` | §14 | Streaming input processing; bounded memory; low allocation parser | `app`, `parser` | Defined | Large-stream tests & post-stability JMH |
| `REQ-TEST-01` | §13 | JUnit 5, AssertJ, jqwik suites + regression test for every defect | `src/test/java` | Defined | `mvn verify` |
| `REQ-OPS-01` | §15, §16 | Static analysis, dependency check, non-root multi-stage Docker, GH Actions CI | `pom.xml`, `Dockerfile`, `.github/` | Blocked on Env | CI & container stdin/stdout test |
| `REQ-DOC-01` | §17 | Complete 7-document set (`README`, `PRD`, `ARCHITECTURE`, `API_AND_INPUT_CONTRACT`, `TESTING`, `SECURITY`, `CONTRIBUTING`) | Repository root | Blocked on `[SPEC-01..10]` | Documentation completeness check |

---

## 2. Test Strategy

Testing uses **JUnit 5** (`junit-jupiter`), **AssertJ**, and **jqwik** (property-based testing), executed through Maven Surefire (unit/property tests) and Failsafe (integration tests):

1. **Custom JSON Parser Suite (`parser`)**
   - Valid flat objects with mixed whitespace (`0x20`, `\t`, `\r`, `\n`), empty objects (syntax valid at parser level, rejected later by field-presence validator), key ordering preservation.
   - Rejection of non-RFC-8259 whitespace (`\u00A0`, `\u000B`, `\u000C`), single-quoted strings, unquoted keys, trailing/leading commas, missing colons, nested objects (`{}`), nested arrays (`[]`), trailing tokens after `}`, and prefix-truncated EOF at every parser state.
2. **String Escape & Control Character Suite (`parser`)**
   - Parameterized verification of every valid escape (`\"`, `\\`, `\/`, `\b`, `\f`, `\n`, `\r`, `\t`, `\uXXXX`).
   - Exhaustive check across all `0x00`–`0x1F` unescaped control characters inside keys and string values.
   - Rejection of invalid escapes (`\a`, `\'`, `\x41`, `\0`, trailing `\`).
3. **Unicode & Surrogate Policy Suite (`parser`, `app`)**
   - Valid 4-hex escapes (`0-9`, `a-f`, `A-F`), supplementary characters via valid high+low surrogate pairs (`\uD83D\uDE00`), invalid hex digits (`\u12G4`), truncated `\u12`.
   - Lone high surrogates, lone low surrogates, reversed surrogates (`\uDC00\uD800`) verified against `[SPEC-12]`.
   - Malformed UTF-8 byte sequences at `BoundedLineReader` (`0xFF`, truncated multi-byte, overlong encodings).
4. **Duplicate Key Suite (`parser`)**
   - Literal duplicate keys (`{"k":1,"k":2}`), non-adjacent duplicates, escape-canonicalized duplicates (`{"k":1,"\u006b":2}`), and case-distinct allowed keys (`{"k":1,"K":2}`).
5. **Signed 64-Bit Integer Boundary Suite (`parser`)**
   - Exact boundaries: `Long.MIN_VALUE` (`-9223372036854775808`), `Long.MAX_VALUE` (`9223372036854775807`), `MIN+1`, `MAX-1`, `MIN-1` (`-9223372036854775809` -> reject), `MAX+1` (`9223372036854775808` -> reject), `0`, `-0` (pending `[SPEC-11]`).
   - Leading zeros (`00`, `01`, `-01`, `-00`), malformed signs (`+1`, `--1`, `-`, `1-`), decimals (`1.0`, `1.`), exponents (`1e3`, `1E+3`), and 20+ digit overflows.
   - **jqwik Property**: Generate arbitrary valid/invalid numeric strings and verify exact equivalence against a `BigInteger` + RFC-integer-grammar oracle across `[Long.MIN_VALUE, Long.MAX_VALUE]`.
6. **Validation Layer Suite (`validation`)**
   - Verify separation of structural, field presence (missing each of the 6 fields individually), type mismatch (per field), and domain constraint violations (pending `[SPEC-01..03]`).
7. **Risk Calculation & Threshold Boundary Suite (`risk`)**
   - Direct formula tests, arithmetic overflow guard tests, and `threshold - 1`, `threshold`, `threshold + 1` checks for every comparison operator (pending `[SPEC-04..06]`).
8. **Rejection Precedence Suite (`rules`)**
   - Single-rule triggers, pairwise overlaps, and all-rules-triggered combinations verifying exact deterministic ordering and reason preservation (pending `[SPEC-07..08]`).
9. **Error Isolation, Resource Limits & Security Suite (`app`, `security`)**
   - Multi-line mixed streams (valid -> malformed JSON -> oversized line -> invalid UTF-8 -> validation failure -> valid) confirming 1:1 output count, exact line ordering, zero state leakage, and bounded drain recovery.
   - Verification of `maxLineLengthBytes`, `maxInputSizeBytes`, `maxFieldCount`, `maxStringLength`, and `maxUnicodeEscapes` enforcement without unbounded heap growth.
   - Assertion that `stdout` never contains stack traces and `stderr` diagnostic logs never contain raw sensitive request values.
   - **jqwik Property**: Arbitrary sequences of valid JSON request lines interleaved with arbitrary corrupted byte/text lines preserve validity and order of all valid lines.
10. **End-to-End, Static Analysis & Container Suite**
    - End-to-end `stdin` -> `stdout` CLI execution tests (pending `[SPEC-09..10]`).
    - Maven Enforcer (no Jackson/Gson), SpotBugs / Checkstyle / OWASP Dependency-Check, and Docker `stdin`/`stdout` smoke test.

---

## 3. Phased Implementation Plan (Phases 1–12)

| Phase | Deliverables | Dependencies / Blockers | Exit Gate |
| :--- | :--- | :--- | :--- |
| **Phase 1** | Spec analysis, placeholders, RTM, architecture, package layout, test strategy, plan | None (Produces placeholders for `SPEC-01..15`) | User review & spec answers |
| **Phase 2** | `pom.xml` (Java 21, JUnit 5, AssertJ, jqwik, Enforcer, static analysis), `config`, `errors`, initial `domain` | `[SPEC-15]` + JDK 21/Maven; `[SPEC-01..03]` for final `ReturnRequest` | `mvn test-compile` & config/error unit tests pass |
| **Phase 3** | `ParserCursor`, `StrictJsonParser`, `ParsedJsonObject`, duplicate-key & nesting rejection | `[SPEC-11]`, `[SPEC-13]` | Parser syntax & duplicate-key tests pass |
| **Phase 4** | `StrictInt64Parser`, `JsonStringDecoder` (escapes, `\uXXXX`, surrogate pairs) | `[SPEC-11]` (`-0`), `[SPEC-12]` | Int64 boundary, escape, Unicode & jqwik tests pass |
| **Phase 5** | Layered `RequestValidator` (`Structural`, `Presence`, `Type`, `Domain`) & `ReturnRequest` | **Blocked on `[SPEC-01]`, `[SPEC-02]`, `[SPEC-03]`** | Validation unit suite passes |
| **Phase 6** | Standalone `RiskCalculator` & overflow-safe threshold evaluation | **Blocked on `[SPEC-04]`, `[SPEC-05]`, `[SPEC-06]`** | Risk & threshold boundary tests pass |
| **Phase 7** | `RejectionRule` implementations & `OrderedRejectionEvaluator` | **Blocked on `[SPEC-07]`, `[SPEC-08]`** | Rejection precedence tests pass |
| **Phase 8** | `BoundedLineReader`, `LineProcessor`, `ProcessingEngine`, `ParcelPolicyApplication` | `[SPEC-13]`, `[SPEC-14]` | Isolation, drain-recovery & streaming tests pass |
| **Phase 9** | `OutputSerializer`, `JsonStringEscaper` (`stdout`/`stderr` isolation) | **Blocked on `[SPEC-09]`, `[SPEC-10]`** | Output contract & escaping tests pass |
| **Phase 10** | Full JUnit 5, AssertJ, jqwik property-based, adversarial & E2E suites | Phases 2–9 complete | `mvn verify` passes 100% |
| **Phase 11** | Security hardening, log sanitization audit, SpotBugs/Checkstyle/CVE scan | `[SPEC-14]`, Phase 10 | Zero critical static/security findings |
| **Phase 12** | Multi-stage non-root `Dockerfile`, `.github/workflows/ci.yml`, 7 required docs | All phases & Docker/CI env | CI green, Docker stdin/stdout test passes, docs complete |
