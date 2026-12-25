# Phase 5 checklist — Determination

status=planned

Plan: [Phase 5](phase-5.md).
Owner: goldenport-core development.

## Stage: Producer delivery

Stage Status:
- Current status: OPEN
- Owner: goldenport-core development
- Update rule: Record actual API, specification, validation and handoff acceptance.
- Closure basis: CORE-06–CORE-10 below; no implementation is claimed.

- [ ] CORE-06: The owner accepts the function type, the new Phenomenon and Taxonomy values
      and the facets, in agreement with CNCF P114-04, and decides on the sentence in the
      Consequence rules.
- [ ] CORE-07: Specification and executable specification fix the meaning: a negative
      value is a success with `Interpretation.success`, a failed evaluation has no
      Determination, and equal inputs give Conclusions that match under `isMatch`.
- [ ] CORE-08: `apply` returns the value of `evaluate`, `map` keeps the Conclusion, and a
      failure passes through unchanged.
- [ ] CORE-09: A list of several references keeps its pairing in a Record and in JSON. The
      types refer to no rule, Fact or runtime type. Existing codes and the specifications
      for failures pass unchanged.
- [ ] CORE-10: The Observation specification and the Conclusion reference include a normal
      evaluation. Independent review is complete, and a released version is handed to CNCF
      with its API and limitations.
