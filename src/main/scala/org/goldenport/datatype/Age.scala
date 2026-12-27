package org.goldenport.datatype

import scala.language.strictEquality
import cats.*
import cats.implicits.*
import cats.syntax.all.*
import io.circe.{Codec, Decoder, Encoder, HCursor, Json}
import org.goldenport.Consequence
import org.goldenport.convert.ValueReader
import org.goldenport.observation.{Descriptor, Taxonomy}
import org.goldenport.schema.DataConfidentiality

/*
 * @since   Sep. 17, 2025
 *  version Nov. 19, 2025
 *  version Feb. 19, 2026
 *  version Apr. 14, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
abstract class Age() extends NonNegativeInt() {
  import Age._

  override protected def value_Max = Some(MAX_DEFAULT)
}

object Age {
  final val MAX_DEFAULT = 150

  given ValueReader[Age] with
      def readC(v: Any): Consequence[Age] = v match
        case a: Age => Consequence.success(a)
        case i: Int => createC(i)
        case l: Long if l.isValidInt => createC(l.toInt)
        case s: String =>
          try
            createC(s.trim.toInt)
          catch
            case _: NumberFormatException =>
              _invalid(s)
        case _ => _invalid(v)

  // Age is serialized as an integer.
  // Decoder uses emap so validation errors can be returned later.
  given Codec[Age] = Codec.from(
    Decoder.decodeInt.emap { n =>
      // Add validation logic if needed:
      // if (n < MIN || n > MAX) then Left("Invalid age value")
      Right(Age(n))
    },
    Encoder.encodeInt.contramap(_.value)
  )

  case class Instance(value: Int) extends Age() {
  }

  def apply(p: Int): Age = Instance(p)

  def createC(p: Int): Consequence[Age] = Consequence(Instance(p))

  def parse(p: String): Consequence[Age] = p.toIntOption.fold(_invalid(p))(createC)

  private def _invalid(value: Any): Consequence[Age] =
    Consequence.fail(
      Taxonomy.valueInvalid,
      "Invalid Age value",
      Vector(Descriptor.Facet.Value(Confidential(value, DataConfidentiality.Personal)))
    )
}
