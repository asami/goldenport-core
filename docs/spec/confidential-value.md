# Confidential Value

Status: normative. The executable specifications are
[`ConfidentialSpec`](../../src/test/scala/org/goldenport/datatype/ConfidentialSpec.scala) and
[`ConfidentialErrorSpec`](../../src/test/scala/org/goldenport/observation/ConfidentialErrorSpec.scala).

## Type

`org.goldenport.datatype.Confidential[A]` holds a value with its `DataConfidentiality`.

| Access | Result |
| --- | --- |
| `expose` | The raw value. The caller takes responsibility for it |
| `print` | The raw text, by the contract of `Presentable` |
| `display`, `show`, `log`, `toString`, `embed`, `pretty`, `tooltip` | `[redacted]` |
| `fingerprint` | `[redacted]`, because a digest of a value with few candidates can be guessed |
| Member of a Record written as JSON, YAML or XML | `[redacted]`, and the conversion succeeds |
| circe `Encoder` | `[redacted]`. There is no `Decoder` |
| `ExternalValueEncoder` without an adapter | Failure, so that a mask is never stored as data |

- `Confidential.protect(value, confidentiality)` wraps a value only when
  `shouldRedactByDefault` is true. Use it where a schema or parameter definition gives the
  confidentiality.
- `Confidential(value)` uses `Sensitive`. Use it when the confidentiality is not known.
- `Confidential.protectRecord(record)` keeps the keys and wraps each value.
- `Confidential.mask(value)` replaces confidential values by the mask, also in collections.

`Password` has the same presentation. Its codec still carries the raw value.

## Presentation

`Presentable.show` defaults to `display`, so a type that masks `display` is masked in
`toString`. `Presentable.display` of a collection uses `display` of its elements.
A log or an error message MUST NOT use `print` or `expose`.

## Errors

- An error MUST carry an input value in a facet such as `Facet.Value` or `Facet.Actual`, and
  MUST NOT put it into the text of a message or an exception.
- A value whose confidentiality requires masking MUST be held as `Confidential` in the facet.
- A reader that does not know the confidentiality of its input holds it as `Confidential`.
- `Facet.Value`, `Expected`, `Actual`, `Limit` and `RecordData` keep the mask in every output
  except their own `print`. Their `toRecord` contains the mask, not the value.
- An error of an Operation parameter follows the confidentiality of its `ParameterDefinition`.
- A missing Record key reports the keys of the Record, and holds the values as `Confidential`.
- A missing input of an HTTP request reports the method and the path only.

## Limits

Core cannot mask a value that its supplier passes as a plain type. The following facets hold
plain text, and their suppliers MUST NOT put confidential values into them: `Message`,
`Exception`, `Input`, `Args`, `Properties`, `Key`, `Id`, `Name` and `State`.
