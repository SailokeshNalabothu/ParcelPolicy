# ParcelPolicy — System Architecture

> **Status**: Phase 1 Architecture Baseline
> **Authoritative Contract Dependencies**: Domain fields, risk scoring, rejection rules, and output/error schemas marked `[SPEC-XX]` are governed by [SPECIFICATION_PLACEHOLDER.md](file:///c:/Users/sailo/OneDrive/Desktop/ParcelPolicy/SPECIFICATION_PLACEHOLDER.md) and must not be hardcoded until resolved.

---

## 1. Architectural Style & Design Principles

`ParcelPolicy` is a **stateless-per-line modular monolith** built on Java 21 with zero third-party JSON parsing dependencies.

Core engineering invariants:
1. **Strict Acyclic Layering**: Business domain, errors, and configuration form the inner core; parsing, validation, risk scoring, rule evaluation, serialization, and stream orchestration have unidirectional dependencies.
2. **Zero Cross-Line State**: Every input line executes inside an isolated per-line processing context. No request fields, buffers, parser cursors, or error flags carry over from line `N` to line `N+1`.
3. **Untrusted Input Boundary**: All bytes from `stdin` are treated as hostile until decoded with strict UTF-8 validation, bounded against resource exhaustion, parsed by the custom flat-JSON cursor, and promoted into immutable typed domain objects (`record`s).
4. **Zero-Dependency Custom Parser & Serializer**: Core JSON parsing and output serialization are implemented directly without Jackson, Gson, or any external JSON library (enforced via Maven Enforcer plugin).
5. **Channel & Log Isolation**: `stdout` is strictly reserved for one machine-readable decision/error record per processed input line. Diagnostics go exclusively to `stderr` with request payload values redacted and no stack traces leaked into normal output.

---

## 2. Processing Pipeline

```text
  [InputStream (stdin)]
           │
           ▼  UTF-8 CharsetDecoder (CodingErrorAction.REPORT)
  1. Input Adapter (app.BoundedLineReader)
           │  • Enforces maxLineLengthBytes BEFORE full-line allocation
           │  • Enforces maxInputSizeBytes (when bounded)
           │  • On line-length overflow: drains bytes to '\n'/EOF, emits ResourceLimitException
           ▼
  2. Line Processor (app.LineProcessor)
           │  • Establishes per-line try/catch isolation boundary & 1-based lineNumber
           │  • Separates recoverable line errors from fatal stream/configuration errors
           ▼
  3. Strict JSON Parser (parser.StrictJsonParser)
           │  • Cursor-based flat-JSON object parser (no recursion, no nested {} / [])
           │  • Enforces maxFieldCount, maxStringLength, maxUnicodeEscapes
           │  • Validates delimiters, colons, commas, RFC 8259 whitespace, escapes, surrogates
           │  • Rejects canonicalized duplicate keys, trailing garbage, incomplete input
           │  • Delegates signed 64-bit integer parsing to overflow-safe StrictInt64Parser
           ▼  ParsedJsonObject (ordered entries + SourcePosition metadata)
  4. Request Validator (validation.RequestValidator)
           │  • Stage A: Structural validation (field count, unknown-key policy [SPEC-03])
           │  • Stage B: Field presence validation (all 6 mandatory fields [SPEC-01])
           │  • Stage C: Type validation (strict expected scalar type per field [SPEC-02])
           │  • Stage D: Domain validation (ranges, non-blank/enum constraints [SPEC-02])
           ▼
  5. Typed Request Model (domain.ReturnRequest)
           │  • Immutable Java 21 record constructed only after Stage A–D pass
           ├───────────────────────────────────────────┐
           ▼                                           │
  6. Risk Calculator (risk.RiskCalculator)             │
           │  • Pure deterministic calculation [SPEC-04..06]
           │  • Overflow-safe arithmetic               │
           ▼  RiskAssessment                           ▼
  7. Ordered Rejection Evaluator (rules.OrderedRejectionEvaluator)
           │  • Immutable ordered List<RejectionRule> [SPEC-07..08]
           │  • Preserves rejection reasons & deterministic precedence
           ▼
  8. Decision Result (domain.DecisionResult)
           │  • Sealed algebraic outcome: Approved | Rejected | Error [SPEC-09..10]
           ▼
  9. Output Serializer (output.OutputSerializer)
           │  • Deterministic single-line serialization to stdout [SPEC-09..10]
           │  • Strict RFC 8259 string escaping (output.JsonStringEscaper)
           ▼
  [stdout: 1 record per line]      [stderr: sanitized diagnostics only]
```

---

## 3. Package Structure & Dependency Matrix

Root package (pending `[SPEC-15]`): `com.parcelpolicy`

```text
src/main/java/com/parcelpolicy/
├── app/         # ParcelPolicyApplication, ProcessingEngine, LineProcessor, BoundedLineReader
├── config/      # EngineConfig, ResourceLimits (validated immutable configuration)
├── domain/      # ReturnRequest [SPEC-01..03], RiskAssessment [SPEC-04..06],
│                # RejectionReason [SPEC-07], DecisionResult [SPEC-09..10]
├── errors/      # ErrorCategory, ErrorCode, SourcePosition, ParcelPolicyException hierarchy,
│                # JsonParseException, ResourceLimitException, RequestValidationException,
│                # DiagnosticLogger
├── output/      # OutputSerializer [SPEC-09..10], JsonStringEscaper
├── parser/      # ParserCursor, StrictJsonParser, JsonStringDecoder, StrictInt64Parser,
│                # ParsedJsonObject, ParsedValue
├── risk/        # RiskCalculator [SPEC-04..06]
├── rules/       # RejectionRule, OrderedRejectionEvaluator [SPEC-07..08]
└── validation/  # RequestValidator, StructuralValidator, FieldPresenceValidator,
                 # TypeValidator, DomainValidator
```

### Allowed Compile-Time Dependencies

| Package | Allowed Dependencies | Forbidden Dependencies |
| :--- | :--- | :--- |
| `errors` | *(JDK only)* | All other engine packages |
| `config` | `errors` | `app`, `parser`, `validation`, `domain`, `risk`, `rules`, `output` |
| `domain` | *(JDK only, or `errors.ErrorCode` if referenced)* | `app`, `parser`, `validation`, `risk`, `rules`, `output` |
| `parser` | `config`, `errors` | `app`, `validation`, `domain`, `risk`, `rules`, `output` |
| `validation` | `parser`, `domain`, `config`, `errors` | `app`, `risk`, `rules`, `output` |
| `risk` | `domain`, `config`, `errors` | `app`, `parser`, `validation`, `rules`, `output` |
| `rules` | `domain`, `risk`, `config` | `app`, `parser`, `validation`, `output` |
| `output` | `domain`, `errors`, `config` | `app`, `parser`, `validation`, `risk`, `rules` |
| `app` | All engine packages (composition root only) | Business logic duplication |

---

## 4. Key Engineering & Security Decisions

1. **Byte-Bounded Streaming Line Reader (`app.BoundedLineReader`)**:
   `BufferedReader.readLine()` buffers unbounded bytes until a newline, exposing the JVM to `OutOfMemoryError` on malformed multi-gigabyte lines. `BoundedLineReader` reads bounded UTF-8 chunks up to `maxLineLengthBytes`; if exceeded, it transitions into a **drain-to-newline state** (discarding bytes until `\n` or EOF) and throws `ResourceLimitException` for that single line, preserving synchronization and isolation for all subsequent lines.
2. **Strict UTF-8 Decoding**:
   Uses `StandardCharsets.UTF_8.newDecoder()` configured with `CodingErrorAction.REPORT` for malformed input and unmappable characters so invalid byte sequences trigger deterministic line errors instead of silent `U+FFFD` replacement.
3. **Canonical Duplicate-Key Detection in `StrictJsonParser`**:
   Keys are decoded (validating escapes and `\uXXXX` surrogate rules) *before* checking uniqueness against a per-object seen-key `Set<String>` (capped at `maxFieldCount`). This guarantees escape-aliased duplicates (e.g., `"a"` and `"\u0061"`) are caught and rejected.
4. **Negative-Space Signed 64-Bit Integer Parsing (`StrictInt64Parser`)**:
   Digits are accumulated negatively toward `Long.MIN_VALUE` (`-9223372036854775808L`) using pre-multiplication and pre-subtraction overflow checks (`limit / 10` and remainder comparison). Positive values are negated at the end only if `accumulator >= -Long.MAX_VALUE`, avoiding `Long.MIN_VALUE` overflow and intermediate `long` wraparound.
5. **Explicit Ordered Rejection Pipeline (`rules.OrderedRejectionEvaluator`)**:
   Rules are registered in an immutable `List<RejectionRule>` (never `Set` or `HashMap`). Execution semantics (first-match vs. collect-all) remain parameterized/blocked on `[SPEC-08]`.
6. **Sanitized Diagnostics (`errors.DiagnosticLogger`)**:
   Error messages returned by `parser` / `validation` identify `ErrorCode`, `SourcePosition` (1-based line, 1-based column, char offset), and offending field *name* (when structural/type error), while never echoing raw untrusted field *values* or stack traces into output or logs.
