# Why a successful evaluation carries a Conclusion

Date: 2026-12-25
Status: design rationale, not a contract
Related: [Determination](../../../notes/determination.md), [Phase 5](../../../phase/phase-5.md)

## Problem

A rule that is false has to explain itself, and so do calculations and derivations. In
Core, only `Consequence.Failure` carries a Conclusion, while `Consequence.Success` has the
value alone. A false rule is a successful evaluation, so there was no place for its reason.

## Alternatives

| Alternative | Reason it was not selected |
| --- | --- |
| Treat a false rule as a failure | The evaluation worked. Callers could not tell a negative answer from a broken one |
| Return the value and the reason as one value | The declared type of the function would no longer be its value, and a nested call would have to unpack it |
| Define the types in the rule engine | Explaining a result is not specific to rules. The owner chose goldenport as the place |
| Add an explanation to `Consequence.Success` | Every use of Consequence would be affected for the sake of a few functions |
| A new metadata type with a reason, evidence and definitions | The owner preferred Conclusion, which already defines classification, cause, severity and output. Two vocabularies for an explanation would have to be kept in step |
| Hold missing information in the new type | The owner decided to extend Conclusion, so that an explanation has one form for success and failure |

## Function type

An abstract class with a definition, an `evaluate` method and an `apply` method for the
value alone was considered. The owner chose a type declaration. An ordinary function can
then be used without a base class, and generated and external implementations have the
same form. In return, a function cannot name its own definition, so its identifier and
version have to be held by whoever registers it.

## Name

`Result` was the first name. It matches the example that the Consequence rules forbid, and
says nothing about the explanation. `Finding` suggests a problem in audit and security,
`Judgment` fits a calculation poorly, and `Verdict` sounds like pass or fail. The owner
chose `Determination`: what was determined, and on what grounds. It is longer, but it
stands well beside Consequence, Conclusion, Observation and Disposition.

## Tradeoffs

- A reader who knows Conclusion needs nothing new to read an explanation.
- Conclusion was shaped for failures. Its interpretation allows success, but its
  phenomenon and taxonomy do not, so a small extension is needed.
- A Conclusion that explains a success must be converted before it is used as a failure.
  Forgetting this would produce a failure with web code 200.
- `Consequence[Determination[T]]` is a second level around the value. A caller
  that does not need the reason maps it to the usual `Consequence[T]`.
