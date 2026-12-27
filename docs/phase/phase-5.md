# Phase 5 — Determination

status=planned
execution_started=false

Purpose: A function returns a value and, apart from it, a Conclusion that explains it.
Progress: [Phase 5 checklist](phase-5-checklist.md).
Notes: [Determination](../notes/determination.md).

Planned: 2026-12-25
Consumers: CNCF Phase 114 Stage 2 ([goldenport-cncf PR 8](https://github.com/asami/goldenport-cncf/pull/8), P114-04 and P114-05),
and through it Cozy Phase 99 and `textus-fact-lens` Phase 1.

## Scope

- `Determination`, and the type declaration `DeterminationFunction` for a function that
  returns `Consequence[Determination[T]]`.
- The extension that lets a Conclusion explain a normal evaluation: one value each in
  Phenomenon and Taxonomy, a facet for references to the inputs, and a factory. The facet
  for definitions is part of CORE-11.
- Confidential values in structured errors: a type that masks a value, and output of
  facets, collections and Records that keeps the masking (CORE-11). This stage is
  independent and goes first. It also lets a Conclusion present parallel errors side by
  side, apart from errors that a later one overwrote.
- The wording of the Observation specification and the Conclusion reference.

## Outside this Phase

- Rules, Facts, the outcomes *not matched* and *unknown*, and the Conclusion for each kind
  of rule. CNCF owns them.
- The conversion of a negative value into a failure. The consumer owns it.
- Changes to the structure of Consequence, or of Conclusion beyond the parallel errors of
  CORE-11, to existing values and codes, or
  to the meaning of failures. The masking changes the text output of a failure
  that holds a confidential value.
- Joining the Conclusions of several Determinations.

## Dependencies and handoff

CORE-11 depends on no other item, on no CNCF Phase and on no rule type. It can be
implemented and released before the rest. [PR 2](https://github.com/asami/goldenport-core/pull/2) implements it, together
with structured errors for ranges, deviations and violated rules, and with parallel errors.

For CORE-06 to CORE-10, the owner accepts the types together with CNCF P114-04 before
implementation. A Conclusion that holds values also needs CORE-11. Core then
returns a released version to CNCF, and does not wait for the completion of a consumer's
Phase.

[Phase 4](phase-4.md) is independent. Its scope, IDs and priority are unchanged, and
neither Phase waits for the other. The closed Phase 2.9 is not reopened. The owner has asked for
the correction in CORE-11. For the other items this plan authorizes no implementation,
execution or publication.
