# Phase 5 checklist — Determination

status=planned

Plan: [Phase 5](phase-5.md).
Owner: goldenport-core development.

## Stage: Confidential values in structured errors

Stage Status:
- Current status: OPEN
- Owner: goldenport-core development
- Update rule: Record actual API, specification, validation and release.
- Closure basis: CORE-11 below. It is independent of the next stage and goes first.
- Implementation: [PR 2](https://github.com/asami/goldenport-core/pull/2), open and not merged.

- [ ] CORE-11: A type holds a value with its confidentiality and masks it. A confidential
      value in this type does not appear in `display`, `show`, `log`, a Record or JSON of
      a facet, a collection or a Conclusion. JSON output is not an error record. Errors
      that carry such values are structured errors. `Facet.Definitions` identifies a
      definition by UniversalId, path and version. A Conclusion keeps parallel errors
      side by side (`parallel`), gives all errors to present (`errors`), and gives the
      errors that a later one overwrote (`overwritten`). `operationInvalid` takes facets.

## Stage: Producer delivery

Stage Status:
- Current status: OPEN
- Owner: goldenport-core development
- Update rule: Record actual API, specification, validation and handoff acceptance.
- Closure basis: CORE-06–CORE-10 below; no implementation is claimed.

- [ ] CORE-06: The owner accepts the name of the facet for the inputs, and decides whether
      a Conclusion holds values, with confidential ones as `Confidential`, in agreement with CNCF P114-04.
- [ ] CORE-07: Specification and executable specification fix the meaning: a negative
      value is a success with `Interpretation.success`, a failed evaluation has no
      Determination, and equal inputs give Conclusions that match under `isMatch`.
- [ ] CORE-08: An ordinary function of the declared shape is accepted as a
      `DeterminationFunction`, and `map` on a Determination keeps the Conclusion.
- [ ] CORE-09: A list of several references keeps its pairing in a Record and in JSON. The
      types refer to no rule, Fact or runtime type. Existing codes and the specifications
      for failures pass unchanged.
- [ ] CORE-10: The Observation specification and the Conclusion reference include a normal
      evaluation. Independent review is complete, and a released version is handed to CNCF
      with its API and limitations.
