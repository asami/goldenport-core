# Consequence

## Role

`Consequence` represents success or failure as values.
Failures are carried by `Conclusion`.

## Failure Recovery

`recoverWith` evaluates its callback only for a `Failure`. A `Success` is
preserved without evaluating the callback, and a successful recovery returns
the callback's `Success` unchanged.

When recovery fails, the returned conclusion remains the outermost failure.
Its observation, taxonomy, status, interpretation, severity and disposition
are preserved. The original causal history precedes the recovery history in
`Conclusion.causes`, so a failed recovery retains the failure it tried to handle.
This linking does not use `Conclusion.combine` or `++`, whose severity
aggregation remains unchanged.

Overlap is determined by reference identity of the actual `previous` links.
Returning the original conclusion, or a conclusion already linking its full
history, preserves that chain unchanged. Partially shared history occurs once:
original causes keep their order, followed by recovery causes that are not
already present. Distinct conclusions with equal values remain distinct causes.
If the callback returns a strict ancestor of the original, that returned
ancestor moves to the outermost position; the other original causes retain
their order. In that case, outermost identity and uniqueness take precedence
over the ancestor's former chronological position.

Callback exceptions follow `Consequence.run`: `NonFatal` exceptions become
failures and retain the original history; exceptions excluded by `NonFatal`
propagate unchanged.

`recoverWithReplacingConclusion` provides explicit replacement semantics.
It uses the same callback and exception policy, but returns the callback's
failure without adding the original history. Choose it when intentionally
discarding prior diagnostics, for example when replacing a sensitive internal
failure with a public conclusion. `recover`, `recoverConclusion`, `leftMap`
and `transform` retain their existing contracts.

A callback returning a reclassified `copy` creates a distinct outer cause;
its shared `previous` ancestry is retained once. For annotation-only changes
that should keep a single failure, use `leftMap` or explicit replacement.
`combine` and `++` preserve the oldest cause instance and copy linked causes
when rebuilding their histories. Recovery recognizes a shared oldest cause,
but cannot identify copied original causes by reference. For example, returning
`original ++ recovery` retains a single original when it has no `previous`;
when the original has a previous cause, its aggregated copy is distinct and
both occurrences remain. Callbacks that already assemble the desired complete
history through aggregation can return it through
`recoverWithReplacingConclusion` to preserve that exact history.

These contracts are specified by `ConsequenceSpec`. `ConclusionSpec` specifies
the separate severity and ordering contract of `combine` and `++`.

## Conclusion.message

`Conclusion.message` is derived from the observation:

- `Conclusion.message` = `Observation.displayMessage`

This keeps the message deterministic and consistent with core observation data.

## Exception and Escalation Use

The derived message is used for system-facing summaries in:

- `ConsequenceException`
- `RAISE` / `RAISEC` escalation helpers

These uses are non-UI and rely on the same deterministic message source.


## Working Specification (Executable Spec)

This specification is complemented by an executable *working specification*
implemented as ScalaTest tests.

- Markdown specifications in this document describe **design intent and semantics**.
- ScalaTest specifications serve as **executable, verifiable semantics** that
  MUST remain consistent with this document.

See the following test as the authoritative working specification for
validation-style usage of `Consequence`:

- `ConsequenceValidationSpec` (ScalaTest, AnyWordSpec)

When updating behavior related to:
- `Consequence.zip` / `zipN`
- `Conclusion.++` aggregation
- validation-style composition

both this document **and** the corresponding working specification
MUST be updated together.

## Conclusion Aggregation (`++`)

`Conclusion.++` combines two `Conclusion` instances by aggregating
their semantic failure information.

### Observation Order

- Observations are concatenated in order.
- The left-hand side observations come first, followed by the right-hand side.

```
(c1 ++ c2).observations
  = c1.observations ++ c2.observations
```

- No reordering, deduplication, or grouping is performed.
- The order is deterministic and significant.

### Severity Composition

- The resulting severity is the maximum (most severe) of the two.

```
(c1 ++ c2).severity
  = max(c1.severity, c2.severity)
```

This ensures that the aggregated conclusion represents the most critical failure.

### Cause Composition

- If both conclusions have the same cause, that cause is preserved.
- If the causes differ, the resulting cause is set to `Composite`.

This reflects that multiple independent failures contributed to the result.

### Properties

- `Conclusion.++` is associative.
- `Conclusion.++` is not commutative.
- No semantic information is lost during aggregation.

`Conclusion.++` is primarily used by applicative-style composition
(`Consequence.zip`, `zipN`) to collect and represent multiple failures.
