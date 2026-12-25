package org.goldenport.datatype

import cats.data.{NonEmptyList, NonEmptyVector}
import io.circe.Encoder
import org.goldenport.record.{Field, Record}
import org.goldenport.schema.DataConfidentiality
import org.goldenport.text.Presentable

/**
 * A value held with its confidentiality.
 *
 * The value is masked in every presentation except `print`, which is raw by
 * the contract of Presentable. A consumer that needs the value itself calls
 * `expose`. The mask is fixed, so it tells neither the length nor the content.
 *
 * This is not a case class, so that Product access cannot reveal the value.
 */
/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
final class Confidential[+A] private (
  private val _value: A,
  val confidentiality: DataConfidentiality
) extends DataType() {
  /** Returns the raw value. Do not use the result in a log or an error message. */
  def expose: A = _value

  def map[B](f: A => B): Confidential[B] =
    new Confidential(f(_value), confidentiality)

  def print: String = Presentable.print(_value)

  override def display: String = Confidential.MASK
  override def show: String = Confidential.MASK
  override def embed(width: Int): String = Confidential.MASK

  // A digest of the raw value would allow a guess of a value with few candidates.
  override def fingerprint: String = Confidential.MASK

  override def equals(rhs: Any): Boolean = rhs match {
    case that: Confidential[?] =>
      confidentiality == that.confidentiality && _value == that._value
    case _ => false
  }

  override def hashCode: Int = (_value, confidentiality).hashCode
}

object Confidential {
  val MASK: String = "[redacted]"

  /** The default is for a value whose confidentiality is not known. */
  def apply[A](
    value: A,
    confidentiality: DataConfidentiality = DataConfidentiality.Sensitive
  ): Confidential[A] =
    new Confidential(value, confidentiality)

  /**
   * Wraps a value when its confidentiality requires masking.
   * A value that is already wrapped, or needs no masking, is returned as is.
   */
  def protect(value: Any, confidentiality: DataConfidentiality): Any =
    value match {
      case m: Confidential[?] => m
      case m if confidentiality.shouldRedactByDefault => Confidential(m, confidentiality)
      case m => m
    }

  /** Keeps the keys of a Record whose confidentiality is not known, and wraps the values. */
  def protectRecord(
    record: Record,
    confidentiality: DataConfidentiality = DataConfidentiality.Sensitive
  ): Record =
    Record(record.fields.map { field =>
      Field(field.key, Field.Value.Single(protect(field.value.single, confidentiality)))
    })

  /**
   * Replaces each confidential value by its mask, also inside collections and Records.
   * A value that contains none is returned unchanged.
   */
  def mask(value: Any): Any =
    if (_contains(value)) _mask(value) else value

  private def _contains(value: Any): Boolean = value match {
    case _: Confidential[?] => true
    case _: Password => true
    case m: Record => m.fields.exists(x => _contains(x.value.single))
    case Some(m) => _contains(m)
    case m: NonEmptyVector[?] => m.toVector.exists(_contains)
    case m: NonEmptyList[?] => m.toList.exists(_contains)
    case m: scala.collection.Map[?, ?] => m.exists((k, v) => _contains(k) || _contains(v))
    case m: scala.collection.Seq[?] => m.exists(_contains)
    case m: scala.collection.Set[?] => m.exists(_contains)
    case m: Array[?] => m.exists(_contains)
    case _ => false
  }

  private def _mask(value: Any): Any = value match {
    case _: Confidential[?] => MASK
    case _: Password => MASK
    case m: Record => Record(m.fields.map(x => Field(x.key, Field.Value.Single(mask(x.value.single)))))
    case Some(m) => Some(mask(m))
    case m: NonEmptyVector[?] => m.map(mask)
    case m: NonEmptyList[?] => m.map(mask)
    case m: scala.collection.Map[?, ?] => m.iterator.map((k, v) => mask(k) -> mask(v)).toMap
    case m: scala.collection.Seq[?] => m.iterator.map(mask).toVector
    case m: scala.collection.Set[?] => m.iterator.map(mask).toVector
    case m: Array[?] => m.iterator.map(mask).toVector
    case m => m
  }

  given [A]: Encoder[Confidential[A]] = Encoder.encodeString.contramap(_.display)
}
