package org.goldenport.datatype

import cats.Eq

/*
 * @since   Jul. 23, 2025
 *  version Jan. 20, 2026
 *  version Feb. 17, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
abstract class IntDataType() extends DataType() {
  import IntDataType._

  def value: Int

  override def print = value.toString

  protected def value_min: Int = Integer.MIN_VALUE
  protected def value_max: Int = Integer.MAX_VALUE
  protected def value_Min: Option[Int] = None
  protected def value_Max: Option[Int] = None
  protected def is_valid(p: Int): Boolean
  protected def is_Valid(p: Int): Option[Boolean] = None

  protected final def is_valid_min: Boolean =
    value >= value_min && value_Min.fold(true)(_ <= value)

  protected final def is_valid_max: Boolean =
    value <= value_max && value_Max.fold(true)(_ >= value)

  protected final def is_valid_int(p: Int): Boolean =
    is_valid(p) && is_Valid(p).getOrElse(true)

  require (is_valid_min, "Too small")
  require (is_valid_max, "Too large")
  require (is_valid_int(value), "Invalid value")
}

object IntDataType {
  given eqIntDataType[A <: IntDataType]: Eq[A] = Eq.by(_.value)
}
