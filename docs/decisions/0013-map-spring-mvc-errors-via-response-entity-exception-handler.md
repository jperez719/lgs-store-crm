# 0013: Map Spring MVC errors by extending ResponseEntityExceptionHandler

## Status
Accepted

## Context
`GlobalExceptionHandler` had explicit handlers for our domain exceptions
plus a catch-all `@ExceptionHandler(Exception.class)` that returned 500.
Because a `@RestControllerAdvice` handler runs before Spring's default
exception resolution, the catch-all also intercepted Spring MVC's own
exceptions, which Spring would otherwise have mapped to the correct 4xx
status. Client mistakes were reported as server errors:

| Request | Correct | Returned |
|---|---|---|
| Body with an unknown enum (`"type": "REFUND"`) | 400 | 500 |
| Path variable that is not a UUID (`customerId=abc`) | 400 | 500 |
| Unsupported method (DELETE on transactions) | 405 | 500 |
| Unsupported media type (`text/plain` body) | 415 | 500 |
| Unknown path | 404 | 500 |

The first two were found by the API agent test orchestrator, which
probed the API with malformed input taken from the OpenAPI spec. The
other three were found by checking the same class of bug by hand.
None had been covered by tests. Until logging was added to the
fallback handler during the idempotency work (ADR 0012), these 500s
left no trace in the application logs.

## Decision
Make `GlobalExceptionHandler` extend `ResponseEntityExceptionHandler`.

1. The base class already handles about 20 Spring MVC exceptions and
   picks the correct status for each. All of them pass through one
   method, `handleExceptionInternal`. We override that method once to
   convert the result to our `ErrorResponse` shape:
   - `status`: the status code Spring chose
   - `error`: the standard reason phrase (for example "Bad Request")
   - `message`: the `ProblemDetail` detail Spring provides, falling back
     to the reason phrase
   - Response headers are passed through, so a 405 keeps its `Allow`
     header.
2. `handleMethodArgumentNotValid` is overridden to keep the existing
   validation body ("Validation Failed" plus field-level details).
3. Domain exceptions (`CustomerNotFoundException`,
   `InsufficientCreditException`, `IdempotencyKeyReuseException`,
   `InvalidIdempotencyKeyException`, `DataIntegrityViolationException`
   and so on) keep their explicit handlers.
4. The catch-all `Exception` handler stays as the last resort for real
   server errors, and it logs the exception with its stack trace.
5. The per-exception handlers briefly added for
   `HttpMessageNotReadableException` and
   `MethodArgumentTypeMismatchException` were removed. The base class
   handles both, and keeping them would make Spring refuse to start with
   "Ambiguous @ExceptionHandler method mapped".

## Alternatives considered
- **One handler per Spring exception:** rejected. It fixes only the
  exceptions someone remembers. Every newly encountered one becomes
  another 500 until it is noticed, and the class keeps growing.
- **Remove the catch-all handler:** rejected. Spring's default error
  page would then format real server errors in a different shape from
  every other error, and we would lose the place where unexpected
  exceptions are logged.
- **Switch to RFC 9457 `ProblemDetail` responses throughout**
  (`spring.mvc.problemdetails.enabled`): not now. It is the standard
  format, but it changes the error body clients and tests rely on
  (`error`, `message`, `details`). It is a reasonable future migration
  and would deserve its own ADR.

## Consequences
- Framework-level client errors now return the correct 4xx status
  instead of 500, through one conversion point instead of one handler
  per exception.
- New Spring MVC exceptions are covered automatically, including
  `MissingRequestHeaderException`, which becomes relevant if
  `Idempotency-Key` is made required.
- Framework errors use the generic reason phrase as `error` ("Bad
  Request", "Method Not Allowed") rather than a custom title. Domain
  errors keep their specific titles.
- `message` for framework errors comes from Spring's `ProblemDetail`
  detail. That text is generic and contains no stack traces or SQL, but
  some messages may echo the offending parameter name or value back to
  the client.
- A catch-all handler is still present, so this class of bug can come
  back if someone adds a broad handler for a Spring exception type. The
  API tests below would catch it.
- Verified by `MalformedRequestApiTest` (unknown enum and non-UUID path
  variable return 400, DELETE returns 405 with an `Allow` header,
  `text/plain` returns 415, unknown path returns 404), the existing
  validation and idempotency API tests passing unchanged, and a
  mutation check: removing `extends ResponseEntityExceptionHandler`
  turned the 405, 415 and 404 tests back into 500 failures.
