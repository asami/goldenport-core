package org.goldenport.datatype

import io.circe.{Codec, Decoder, Encoder}
import org.goldenport.Consequence
import org.goldenport.observation.Descriptor
import org.goldenport.schema.DeviationKind

/** An opaque identifier whose spelling is assigned by an external system.
  * Valid values are preserved verbatim up to 4 KiB in UTF-8. Encode them separately
  * when placing them in a URL.
  *
  * @since Nov. 30, 2026
  */
abstract class ExternalId(final val value: String) extends IdentifierBase() {
  override protected final def do_validation_in_init: Boolean = false
  override protected final def length_max: Int = ExternalId.MAX_UTF8_BYTES
  override protected final def is_valid(value: String): Boolean = ExternalId.isValidValue(value)

  require(is_valid(value), "Invalid external identifier")
}

object ExternalId {
  val MAX_UTF8_BYTES: Int = 4096

  final case class Instance private[datatype] (text: String) extends ExternalId(text)

  def isValidValue(value: String): Boolean =
    IdentifierBase.isBoundedValue(value, MAX_UTF8_BYTES)

  def create(value: String): Consequence[ExternalId] =
    if (isValidValue(value)) Consequence.success(Instance(value))
    else Consequence.valueInvalid(
      Descriptor.Facet.Name("ExternalId"),
      Descriptor.Facet.Deviation(DeviationKind.FormatMismatch)
    )

  given Codec[ExternalId] = Codec.from(
    Decoder.decodeString.emap(text =>
      if (isValidValue(text)) Right(Instance(text)) else Left("Invalid external identifier")),
    Encoder.encodeString.contramap(_.value))
}
