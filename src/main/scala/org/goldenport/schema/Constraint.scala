package org.goldenport.schema

/*
 * @since   Dec. 30, 2025
 *  version Dec. 30, 2025
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
sealed trait Constraint {
  def validate(value: Any): Either[ValueDomainError, Unit]

  /** The permitted range, for a constraint that gives one. */
  def range: Option[ValueRange[BigInt]] = None

  /** How the value deviates from this constraint, or None when it is valid. */
  final def deviation(value: Any): Option[DeviationKind] =
    if (validate(value).isRight) None
    else Some(deviation_kind(value))

  protected def deviation_kind(value: Any): DeviationKind
}

sealed trait ValueDomainError
case object ValueDomainError extends ValueDomainError

object Constraint {
  /** The range that all the constraints together permit. */
  def range(constraints: Seq[Constraint]): Option[ValueRange[BigInt]] =
    constraints.flatMap(_.range).groupBy(_.measure).values.toVector match {
      case Vector(ranges) => Some(ranges.reduce(_ intersect _))
      case _ => None
    }

  private def _string_kind(value: Any, kind: DeviationKind): DeviationKind =
    value match {
      case _: String => kind
      case _ => DeviationKind.TypeMismatch
    }

  private def _integer_kind(value: Any, kind: DeviationKind): DeviationKind =
    value match {
      case _: BigInt => kind
      case _ => DeviationKind.TypeMismatch
    }

  final case class Enum(values: Set[String]) extends Constraint {
    protected def deviation_kind(p: Any): DeviationKind = DeviationKind.NotAllowed

    def validate(value: Any): Either[ValueDomainError, Unit] = {
      val rendered = value match {
        case s: String => s
        case other => other.toString
      }
      if (values.contains(rendered)) Right(())
      else Left(ValueDomainError)
    }
  }

  case object NotEmpty extends Constraint {
    protected def deviation_kind(p: Any): DeviationKind = p match {
      case _: String => DeviationKind.Empty
      case _ => DeviationKind.TypeMismatch
    }

    def validate(value: Any): Either[ValueDomainError, Unit] =
      value match {
        case s: String if s.nonEmpty => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class LengthLt(value: Int) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange(upper = Some(ValueRange.Bound(BigInt(value), false)), measure = ValueRange.Measure.Length))
    protected def deviation_kind(p: Any): DeviationKind = _string_kind(p, DeviationKind.TooLong)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case s: String if s.length < value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class LengthLe(value: Int) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange(upper = Some(ValueRange.Bound(BigInt(value), true)), measure = ValueRange.Measure.Length))
    protected def deviation_kind(p: Any): DeviationKind = _string_kind(p, DeviationKind.TooLong)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case s: String if s.length <= value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class LengthGt(value: Int) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange(lower = Some(ValueRange.Bound(BigInt(value), false)), measure = ValueRange.Measure.Length))
    protected def deviation_kind(p: Any): DeviationKind = _string_kind(p, DeviationKind.TooShort)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case s: String if s.length > value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class LengthGe(value: Int) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange(lower = Some(ValueRange.Bound(BigInt(value), true)), measure = ValueRange.Measure.Length))
    protected def deviation_kind(p: Any): DeviationKind = _string_kind(p, DeviationKind.TooShort)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case s: String if s.length >= value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class MinInclusive(value: BigInt) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange.atLeast(value))
    protected def deviation_kind(p: Any): DeviationKind = _integer_kind(p, DeviationKind.BelowMinimum)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case v: BigInt if v >= value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class MinExclusive(value: BigInt) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange.greaterThan(value))
    protected def deviation_kind(p: Any): DeviationKind = _integer_kind(p, DeviationKind.BelowMinimum)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case v: BigInt if v > value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class MaxInclusive(value: BigInt) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange.atMost(value))
    protected def deviation_kind(p: Any): DeviationKind = _integer_kind(p, DeviationKind.AboveMaximum)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case v: BigInt if v <= value => Right(())
        case _ => Left(ValueDomainError)
      }
  }

  final case class MaxExclusive(value: BigInt) extends Constraint {
    override def range: Option[ValueRange[BigInt]] = Some(ValueRange.lessThan(value))
    protected def deviation_kind(p: Any): DeviationKind = _integer_kind(p, DeviationKind.AboveMaximum)

    def validate(input: Any): Either[ValueDomainError, Unit] =
      input match {
        case v: BigInt if v < value => Right(())
        case _ => Left(ValueDomainError)
      }
  }
}
