# Structured Error

Status: normative. The executable specification is
[`StructuredErrorSpec`](../../src/test/scala/org/goldenport/observation/StructuredErrorSpec.scala).
Confidential values are covered by [Confidential Value](confidential-value.md).

## Principle

An error MUST tell what is wrong with a Taxonomy and facets, so that a program can decide
without reading a message. A message alone is deprecated.

| Question | Where |
| --- | --- |
| Where the problem is, and what is wrong in general | `Taxonomy` |
| Which argument, attribute or item | `Facet.Parameter`, `FieldPath`, `Name`, `Key` |
| In which way it deviates | `Facet.Deviation` with one or more `DeviationKind` |
| The permitted range | `Facet.Range` with a `ValueRange` |
| The value found and the value required | `Facet.Actual`, `Facet.Expected` |
| Which rule caused the error | `Facet.Definitions` with a `Definition` of the kind Rule |
| A cause that has no kind of deviation | `Facet.Reason` with a stable code |

## Range

`ValueRange[A]` has an optional lower and upper bound, each inclusive or exclusive, and a
`Measure`: Value, Length or Count. It takes any type with an `Ordering`, such as a decimal
or a date. `deviation(value)` gives the kind of deviation. A confidential bound is wrapped
with `range.map(Confidential(_))` before it goes into a facet.

## Kind of deviation

| Group | `DeviationKind` | Cause kind |
| --- | --- | --- |
| Range | BelowMinimum, AboveMaximum, TooShort, TooLong, TooFew, TooMany | Limit |
| Form | TypeMismatch, FormatMismatch | Format |
| Comparison | Mismatch | Inconsistency |
| Uniqueness | Duplicate | Conflict |
| Presence and choice | Absent, Empty, NotAllowed | none |

`Cause.structured(facets)` sets the cause kind. The detail code of a Conclusion includes the
cause kind, so an error that moves from a message to facets can get a more specific detail
code. Its web code does not change.

A missing argument keeps the symptom Missing, and a conflict keeps the symptom Conflict.
Absent and Duplicate are for errors whose taxonomy has another symptom.

## Definition of a rule

`Definition` has a kind, an optional `UniversalId`, a logical path, and an optional version.

- `Definition.rule(id, path, version)` identifies a rule by its id and also by its path.
- `Definition.function(path, version)` identifies a function by its path.
- The path is a sequence of names and is written as `/a/b/c`. Core gives its segments no
  meaning. It is neither the path in a value (`FieldPath`) nor a position in a source file.
- `Consequence.ruleViolation(definition, facets*)` makes the failure of a violated rule.
- In a failure, each definition of the kind Rule is a rule that caused the failure. The
  cause kind Policy tells that the rule was violated. A rule that could not be evaluated
  is reported with an ordinary failure that has `Facet.Definitions`. A rule that was
  evaluated without causing the failure is not listed.
- In the Conclusion of a successful result, the definitions are those that were evaluated.
  They do not mean a violation.
- One facet holds the whole list, because a Record written as JSON cannot repeat a key.

## Several errors

`Conclusion.errors` gives the errors to present.

- **Side by side:** errors that are aggregated with `zip`, `++` or `combine`, such as those of
  several arguments, are all present in order. `display` shows them all, and the Record has
  them under `parallel`.
- **Overwritten:** when an error replaces another one, for example in a recovery, only the
  last one is present. The others stay in its history, `previous` and `causes`.
- **For diagnosis:** `Conclusion.overwritten` gives the errors that `errors` leaves out,
  oldest first.
- When histories are aggregated, the last error of each history is present.

The status of the aggregate is that of its last error, as before.

## API

```scala
Consequence.argumentOutOfRange("age", ValueRange.between(0, 150), actual)
Consequence.configurationInvalid(
  Descriptor.Facet.FieldPath("source.origin"),
  Descriptor.Facet.Deviation(DeviationKind.Absent)
)
Consequence.ruleViolation(rule, Descriptor.Facet.Deviation(DeviationKind.AboveMaximum))
```

The forms that take only a message, such as `valueInvalid(message)` and
`configurationInvalid(message)`, are deprecated. They stay for compatibility and behave as
before. Each has a form with the same name that takes facets.

These are not deprecated yet: the forms that take a message together with facets, and the
forms that report a defect of the program, such as `unreachableReached(message)`.
