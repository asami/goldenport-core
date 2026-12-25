# Determination

status=draft
scope=goldenport-core result types
authority=non-normative note
date=2026-12-25

A function sometimes has to say why it returned a value. A Determination holds the value
and a Conclusion that explains it. Nothing is implemented. The need comes from the
standard rule model planned in
[goldenport-cncf PR 8](https://github.com/asami/goldenport-cncf/pull/8), but the types here
know nothing about rules.

Plan: [Phase 5](../phase/phase-5.md).
Rationale: [Why a successful evaluation carries a Conclusion](../journal/2026/12/2026-12-25-determination-direction.md).

## Decided

- The value of a function and its explanation are kept apart.
- A function that explains its result is standardized in goldenport.
- The type is `Determination[T](value, conclusion)`, and an evaluation returns
  `Consequence[Determination[T]]`.
- Information that Conclusion lacks is added to Conclusion, not to Determination or to
  another type.

## Proposed types

```scala
final case class Determination[+T](value: T, conclusion: Conclusion) {
  def map[U](f: T => U): Determination[U] = Determination(f(value), conclusion)
}

abstract class DeterminationFunction[-A, +T] {
  def evaluate(input: A): Consequence[Determination[T]]
  final def apply(input: A): Consequence[T] = evaluate(input).map(_.value)
}
```

`zip` and `flatMap` are not offered on Determination. Joining two explanations needs a
rule that no present use requires, and dropping one silently would be wrong.

| Case | Consequence | Conclusion |
| --- | --- | --- |
| A value was determined, including a negative one | Success with a Determination | In the Determination, with `Interpretation.success` |
| The function could not be evaluated | Failure | In the Failure, as today |

## What Conclusion already provides

From reading the source at `f2831cf`:

| Need | Present definition |
| --- | --- |
| An explanation of success | `Interpretation.success`, which gives web code 200. `DefaultErrorSystem.conclude` already creates it for an Observation without an exception |
| What decided the value | Facets of the Cause, such as `Reason`, `Guard`, `Policy` and `Message` |
| A warning | `Severity.Warn` in the optional Assessment |
| A departure from what was expected | `Phenomenon.Deviation` |

## Proposed extensions

The five fields of Conclusion and all present values and codes stay unchanged.

| Addition | Why the present definitions are not enough |
| --- | --- |
| `Phenomenon.Evaluation` and `Taxonomy.Symptom.Normal` | Every present value names a problem |
| `Descriptor.Facet.Evidence` and `Descriptor.Facet.Definitions`, each with one list of identifier, version and path | `Facet.Reference` takes a UniversalId and has no version. Separate `Id` and `FieldPath` facets lose their pairing |
| A factory for a successful Conclusion | The present factories make failures |

- Evidence refers to the inputs that decided the value. Definitions refer to what was
  evaluated. Core does not know what an identifier or path means to a consumer.
- References hold no value of an input. A copied value could reach a reader without
  permission, or stay in a log. The `Value`, `Actual`, `Expected`, `Limit`, `Input` and
  `RecordData` facets can hold one, and the types cannot prevent it. A consumer that needs
  this guarantee has to test it.

## Findings from a trial

The CNCF planning work tried the present types with the released goldenport-core 0.4.3 and
Scala 3.3.8, in temporary code outside the repositories:

- Two Conclusions of the same input differ under `==`, because an Observation has a time.
  `isMatch` leaves out the time and was true.
- Two `Id` facets in one Cause could not be written as JSON: `toJsonString` returned the
  text of an error. One facet therefore has to hold the whole list. Whether the present
  behavior is a defect is a separate question.
- One evaluation with its Conclusion took about 0.4 microseconds on the test machine, so
  the Conclusion need not be optional.

## From a Determination to a failure

A Conclusion with a success interpretation must not be put into `Consequence.Failure` as
it is, because the failure would have web code 200. A consumer that stops on a negative
value first changes the interpretation and the disposition. CNCF does this for rules in
one place, and Core adds no conversion.

## Statements that the extension affects

| Document | Present statement | Proposal |
| --- | --- | --- |
| [Observation specification](../spec/observation-phase-2.9-authoritative.md) | An Observation captures a factual failure record, and Taxonomy tells what is factually wrong | Include the fact that an evaluation was made |
| [Conclusion reference](../goldenport/conclusion.md) | A Conclusion describes an error or abnormal state | Include the explanation of a successful evaluation |
| [Consequence rules](../rules/consequence.md) | No result type parallel to Consequence, such as a custom Result or Outcome | No conflict: a Determination is a value inside a Consequence and does not express failure. One added sentence could say that an operation returns a Determination only inside a Consequence. The owner has not decided this |

These documents are not changed yet. The first two change with the implementation.

## Open questions

| Question | Proposal |
| --- | --- |
| Name of the function type | `DeterminationFunction`, after the type that it returns |
| Names of the new values and facets | As above |
| Interpretation of a negative value | Success. The value itself is negative, and a warning uses the severity |
| Sentence in the Consequence rules | Add it, so that the use is stated where a reader looks for it |
