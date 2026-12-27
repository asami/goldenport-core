package org.goldenport.convert

import java.time._
import java.time.format.DateTimeParseException

import org.goldenport.Consequence
import org.goldenport.datatype.Confidential
import org.goldenport.observation.{Descriptor, Taxonomy}
import org.goldenport.context.ExecutionContext
import org.goldenport.schema.DeviationKind

/*
 * Context-required value reader for temporal types.
 *
 * Temporal conversions may depend on execution assumptions such as timezone/clock/locale.
 */
/*
 * @since   Jan. 16, 2026
 *  version Jan. 16, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
trait TemporalValueReader[T]:
  def read(value: Any)(using ec: ExecutionContext): Consequence[T]

object TemporalValueReader:
  private def _parse_fail[T](name: String, s: String, e: Throwable): Consequence[T] =
    Consequence.fail(
      Taxonomy.valueFormatError,
      s"$name parse failed (${e.getClass.getSimpleName})",
      Vector(Descriptor.Facet.Value(Confidential(s)))
    )

  given TemporalValueReader[Instant] with
    def read(v: Any)(using ec: ExecutionContext): Consequence[Instant] = v match
      case i: Instant => Consequence.success(i)
      case s: String =>
        try Consequence.success(Instant.parse(s.trim))
        catch
          case e: DateTimeParseException => _parse_fail("Instant", s, e)
      case _ =>
        Consequence.valueInvalid(
          Descriptor.Facet.Name("Instant"),
          Descriptor.Facet.Deviation(DeviationKind.TypeMismatch)
        )

  given TemporalValueReader[LocalDate] with
    def read(v: Any)(using ec: ExecutionContext): Consequence[LocalDate] = v match
      case d: LocalDate => Consequence.success(d)
      case s: String =>
        try Consequence.success(LocalDate.parse(s.trim))
        catch
          case e: DateTimeParseException => _parse_fail("LocalDate", s, e)
      case _ =>
        Consequence.valueInvalid(
          Descriptor.Facet.Name("LocalDate"),
          Descriptor.Facet.Deviation(DeviationKind.TypeMismatch)
        )

  given TemporalValueReader[LocalDateTime] with
    def read(v: Any)(using ec: ExecutionContext): Consequence[LocalDateTime] = v match
      case dt: LocalDateTime => Consequence.success(dt)
      case s: String =>
        try Consequence.success(LocalDateTime.parse(s.trim))
        catch
          case e: DateTimeParseException => _parse_fail("LocalDateTime", s, e)
      case _ =>
        Consequence.valueInvalid(
          Descriptor.Facet.Name("LocalDateTime"),
          Descriptor.Facet.Deviation(DeviationKind.TypeMismatch)
        )

  given TemporalValueReader[ZonedDateTime] with
    def read(v: Any)(using ec: ExecutionContext): Consequence[ZonedDateTime] = v match
      case z: ZonedDateTime => Consequence.success(z)
      case s: String =>
        val ss = s.trim
        try
          // If the string contains zone/offset, parse as-is; otherwise assume execution timezone.
          if ss.contains("Z") || ss.contains("+") || ss.contains("-") && ss.contains("T") then
            Consequence.success(ZonedDateTime.parse(ss))
          else
            Consequence.success(LocalDateTime.parse(ss).atZone(ec.timezone))
        catch
          case e: DateTimeParseException => _parse_fail("ZonedDateTime", s, e)
      case _ =>
        Consequence.valueInvalid(
          Descriptor.Facet.Name("ZonedDateTime"),
          Descriptor.Facet.Deviation(DeviationKind.TypeMismatch)
        )

  given TemporalValueReader[Duration] with
    def read(v: Any)(using ec: ExecutionContext): Consequence[Duration] = v match
      case d: Duration => Consequence.success(d)
      case s: String =>
        try Consequence.success(Duration.parse(s.trim))
        catch
          case e: DateTimeParseException => _parse_fail("Duration", s, e)
      case _ =>
        Consequence.valueInvalid(
          Descriptor.Facet.Name("Duration"),
          Descriptor.Facet.Deviation(DeviationKind.TypeMismatch)
        )

