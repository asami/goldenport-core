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
- `DeterminationFunction` is a type declaration, not a class.
- Conclusion gains three things: values for a normal evaluation, facets for the inputs and
  definitions with their versions, and a factory for a successful Conclusion.
- Returning a Determination inside a Consequence is the normal form, not a restriction.

## Types

```scala
final case class Determination[+T](value: T, conclusion: Conclusion) {
  def map[U](f: T => U): Determination[U] = Determination(f(value), conclusion)
}

type DeterminationFunction[-A, +T] = A => Consequence[Determination[T]]
```

Any function of this shape is a DeterminationFunction, so an implementation needs no base
class. A caller that needs only the value writes `f(input).map(_.value)`.

A function value has no identifier or version. **Proposed:** whoever registers the
function holds them, and the evaluator writes them into the Conclusion. CNCF P114-04
settles this for rules.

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

## Extensions

The three additions are decided. The names of the two facets are proposed.

The five fields of Conclusion and all present values and codes stay unchanged.

| Addition | Why the present definitions are not enough |
| --- | --- |
| `Phenomenon.Evaluation` and `Taxonomy.Symptom.Normal` | Every present value names a problem |
| `Descriptor.Facet.Evidence` and `Descriptor.Facet.Definitions`, each with one list of identifier, version and path | `Facet.Reference` takes a UniversalId and has no version. Separate `Id` and `FieldPath` facets lose their pairing |
| A factory for a successful Conclusion | The present factories make failures |

- Evidence refers to the inputs that decided the value. Definitions refer to what was
  evaluated. Core does not know what an identifier or path means to a consumer.
- **Proposed, not decided:** references hold no value of an input. A copied value could reach a reader without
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
| [Consequence rules](../rules/consequence.md) | No result type parallel to Consequence, such as a custom Result or Outcome | No conflict: a Determination does not express failure and does not replace Consequence. A SHOULD rule now recommends returning it inside a Consequence, and names when a bare one is acceptable |

The first two documents change with the implementation.

## Open questions

| Question | Proposal |
| --- | --- |
| Names of the two facets | `Evidence` and `Definitions` |
| Whether evidence may hold the values of the inputs | No, references only |
| Interpretation of a negative value | Success. The value itself is negative, and a warning uses the severity |
