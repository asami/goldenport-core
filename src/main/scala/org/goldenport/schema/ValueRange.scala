package org.goldenport.schema

import org.goldenport.datatype.Confidential
import org.goldenport.record.Record
import org.goldenport.text.Presentable
import org.goldenport.util.SmEnum

/**
 * Permitted range of a value, a length or a count.
 *
 * A side without a bound is open ended. The text form is the interval notation,
 * such as `[0,150]`, `(0,1]` or `[1,*)`.
 */
/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
final case class ValueRange[+A](
  lower: Option[ValueRange.Bound[A]] = None,
  upper: Option[ValueRange.Bound[A]] = None,
  measure: ValueRange.Measure = ValueRange.Measure.Value
) extends Presentable {
  import ValueRange.*

  def print: String = _text(Presentable.print)
  override def display: String = _text(Presentable.display)

  /** The kind of deviation of a value, length or count, or None when it is in the range. */
  def deviation[B >: A](value: B)(using ordering: Ordering[B]): Option[DeviationKind] =
    if (lower.exists(b => if (b.inclusive) ordering.lt(value, b.value) else ordering.lteq(value, b.value)))
      Some(measure.below)
    else if (upper.exists(b => if (b.inclusive) ordering.gt(value, b.value) else ordering.gteq(value, b.value)))
      Some(measure.above)
    else
      None

  def contains[B >: A](value: B)(using Ordering[B]): Boolean =
    deviation(value).isEmpty

  /** For example `range.map(Confidential(_))` when the bounds are confidential. */
  def map[B](f: A => B): ValueRange[B] =
    ValueRange(
      lower.map(b => Bound(f(b.value), b.inclusive)),
      upper.map(b => Bound(f(b.value), b.inclusive)),
      measure
    )

  /** The range that both ranges permit. The measure must be the same. */
  def intersect[B >: A](rhs: ValueRange[B])(using ordering: Ordering[B]): ValueRange[B] = {
    require(measure == rhs.measure, "Ranges of different measures")
    ValueRange(
      _narrower(lower, rhs.lower)(ordering.gt),
      _narrower(upper, rhs.upper)(ordering.lt),
      measure
    )
  }

  private def _narrower[B](a: Option[Bound[B]], b: Option[Bound[B]])(narrower: (B, B) => Boolean): Option[Bound[B]] =
    (a, b) match {
      case (Some(x), Some(y)) =>
        if (narrower(x.value, y.value)) a
        else if (narrower(y.value, x.value)) b
        else Some(Bound(x.value, x.inclusive && y.inclusive))
      case _ => a.orElse(b)
    }

  def toRecord: Record =
    Record.data("measure" -> measure.value) ++ Record.dataOption(
      "lower" -> lower.map(_.toRecord),
      "upper" -> upper.map(_.toRecord)
    )

  private def _text(f: Any => String): String = {
    val left = lower.fold("(*")(b => (if (b.inclusive) "[" else "(") + f(b.value))
    val right = upper.fold("*)")(b => f(b.value) + (if (b.inclusive) "]" else ")"))
    s"$left,$right"
  }
}

object ValueRange {
  final case class Bound[+A](value: A, inclusive: Boolean = true) {
    def toRecord: Record = Record.data(
      "value" -> Confidential.mask(value),
      "inclusive" -> inclusive
    )
  }

  /** What the bounds are compared with. */
  enum Measure(val below: DeviationKind, val above: DeviationKind) extends SmEnum {
    case Value extends Measure(DeviationKind.BelowMinimum, DeviationKind.AboveMaximum)
    case Length extends Measure(DeviationKind.TooShort, DeviationKind.TooLong)
    case Count extends Measure(DeviationKind.TooFew, DeviationKind.TooMany)
  }

  def atLeast[A](value: A): ValueRange[A] =
    ValueRange(lower = Some(Bound(value)))

  def greaterThan[A](value: A): ValueRange[A] =
    ValueRange(lower = Some(Bound(value, false)))

  def atMost[A](value: A): ValueRange[A] =
    ValueRange(upper = Some(Bound(value)))

  def lessThan[A](value: A): ValueRange[A] =
    ValueRange(upper = Some(Bound(value, false)))

  /** Both bounds are inclusive. */
  def between[A](lower: A, upper: A): ValueRange[A] =
    ValueRange(Some(Bound(lower)), Some(Bound(upper)))
}
