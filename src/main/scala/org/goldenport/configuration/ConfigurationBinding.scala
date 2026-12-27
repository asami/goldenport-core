package org.goldenport.configuration

import org.goldenport.Consequence
import org.goldenport.observation.Descriptor
import org.goldenport.schema.DeviationKind

/*
 * @since   Aug.  2, 2026
 * @version Aug.  3, 2026
 * @author  ASAMI, Tomoharu
 */
final class CanonicalParameterId private (
  val value: String
) {
  override def equals(other: Any): Boolean =
    other match {
      case that: CanonicalParameterId => value == that.value
      case _ => false
    }

  override def hashCode(): Int =
    value.hashCode

  override def toString: String =
    value
}

object CanonicalParameterId {
  private val _pattern = "[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+".r

  def parse(value: String): Consequence[CanonicalParameterId] =
    Option(value).filter(_pattern.matches).fold[Consequence[CanonicalParameterId]](
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("parameter.id"),
        Descriptor.Facet.Deviation(DeviationKind.FormatMismatch)
      )
    )(x => Consequence.success(new CanonicalParameterId(x)))
}

trait ConfigurationValueCodec[A] {
  def decode(value: ConfigurationValue): Consequence[A]
  def encode(value: A): Consequence[ConfigurationValue]
}

object ConfigurationValueCodec {
  val string: ConfigurationValueCodec[String] =
    new ConfigurationValueCodec[String] {
      def decode(value: ConfigurationValue): Consequence[String] =
        value match {
          case ConfigurationValue.StringValue(v) => Consequence.success(v)
          case _ => Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("value"),
            Descriptor.Facet.Deviation(DeviationKind.TypeMismatch),
            Descriptor.Facet.Expected("string")
          )
        }

      def encode(value: String): Consequence[ConfigurationValue] =
        Option(value).fold[Consequence[ConfigurationValue]](
          Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("value"),
            Descriptor.Facet.Deviation(DeviationKind.Absent)
          )
        )(x => Consequence.success(ConfigurationValue.StringValue(x)))
    }

  val boolean: ConfigurationValueCodec[Boolean] =
    new ConfigurationValueCodec[Boolean] {
      def decode(value: ConfigurationValue): Consequence[Boolean] =
        value match {
          case ConfigurationValue.BooleanValue(v) => Consequence.success(v)
          case _ => Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("value"),
            Descriptor.Facet.Deviation(DeviationKind.TypeMismatch),
            Descriptor.Facet.Expected("boolean")
          )
        }

      def encode(value: Boolean): Consequence[ConfigurationValue] =
        Consequence.success(ConfigurationValue.BooleanValue(value))
    }

  val bigDecimal: ConfigurationValueCodec[BigDecimal] =
    new ConfigurationValueCodec[BigDecimal] {
      def decode(value: ConfigurationValue): Consequence[BigDecimal] =
        value match {
          case ConfigurationValue.NumberValue(v) => Consequence.success(v)
          case _ => Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("value"),
            Descriptor.Facet.Deviation(DeviationKind.TypeMismatch),
            Descriptor.Facet.Expected("number")
          )
        }

      def encode(value: BigDecimal): Consequence[ConfigurationValue] =
        Option(value).fold[Consequence[ConfigurationValue]](
          Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("value"),
            Descriptor.Facet.Deviation(DeviationKind.Absent)
          )
        )(x => Consequence.success(ConfigurationValue.NumberValue(x)))
    }
}

final class ConfigurationParameter[A] private (
  val id: CanonicalParameterId,
  val codec: ConfigurationValueCodec[A]
)

object ConfigurationParameter {
  def create[A](
    id: CanonicalParameterId,
    codec: ConfigurationValueCodec[A]
  ): Consequence[ConfigurationParameter[A]] =
    if (id == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("parameter.id"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (codec == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("parameter.codec"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else
      Consequence.success(new ConfigurationParameter(id, codec))
}

final class ConfigurationProvenance private (
  val origin: ConfigurationOrigin,
  val layer: String,
  val sourceIdentity: String,
  val inputPath: Option[String],
  val inputSpelling: Option[String],
  val sourceRank: Int,
  val sourceOrdinal: Int,
  val evidence: Vector[String],
  val omittedEvidenceCount: Int,
  val isConfidential: Boolean,
  val sourceType: Option[String]
)

object ConfigurationProvenance {
  private val _maximum_evidence_entries = 16
  private val _maximum_evidence_code_units = 256

  def create(
    origin: ConfigurationOrigin,
    layer: String,
    sourceIdentity: String,
    inputPath: Option[String],
    inputSpelling: Option[String],
    sourceRank: Int,
    sourceOrdinal: Int,
    evidence: Vector[String],
    isConfidential: Boolean,
    sourceType: Option[String] = None
  ): Consequence[ConfigurationProvenance] =
    if (origin == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("provenance.origin"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (!_is_required_text(layer))
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("provenance.layer"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (!_is_required_text(sourceIdentity))
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("provenance.sourceIdentity"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (!_is_optional_text(inputPath))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("provenance.inputPath"))
    else if (!_is_optional_text(inputSpelling))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("provenance.inputSpelling"))
    else if (sourceRank < 0 || sourceOrdinal < 0)
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("provenance.ordering"))
    else if (evidence == null || !evidence.forall(_is_required_text))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("provenance.evidence"))
    else if (sourceType == null || sourceType.exists(x => !_is_required_text(x)))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("provenance.sourceType"))
    else {
      val retained = evidence.take(_maximum_evidence_entries).map(_bound_evidence)
      Consequence.success(
        new ConfigurationProvenance(
          origin,
          layer,
          sourceIdentity,
          inputPath,
          inputSpelling,
          sourceRank,
          sourceOrdinal,
          retained,
          evidence.size - retained.size,
          isConfidential,
          sourceType
        )
      )
    }

  private def _is_required_text(value: String): Boolean =
    Option(value).exists(_.nonEmpty)

  private def _is_optional_text(value: Option[String]): Boolean =
    value != null && value.forall(_is_required_text)

  private def _bound_evidence(value: String): String =
    if (value.length <= _maximum_evidence_code_units)
      value
    else {
      val boundary =
        if (Character.isHighSurrogate(value.charAt(_maximum_evidence_code_units - 1)) &&
          Character.isLowSurrogate(value.charAt(_maximum_evidence_code_units)))
          _maximum_evidence_code_units - 1
        else
          _maximum_evidence_code_units
      value.substring(0, boundary)
    }
}

final class ConfigurationBindingCandidate[A, T] private (
  val parameter: ConfigurationParameter[A],
  val target: T,
  val value: A,
  val provenance: ConfigurationProvenance
)

object ConfigurationBindingCandidate {
  def create[A, T](
    parameter: ConfigurationParameter[A],
    target: T,
    value: A,
    provenance: ConfigurationProvenance
  ): Consequence[ConfigurationBindingCandidate[A, T]] =
    if (parameter == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.parameter"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (target == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.target"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (value == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.value"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (provenance == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.provenance"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else
      parameter.codec.encode(value).map(_ => new ConfigurationBindingCandidate(parameter, target, value, provenance))
}

final class ConfigurationBinding[A, T] private (
  val parameter: ConfigurationParameter[A],
  val target: T,
  val value: A,
  val provenance: ConfigurationProvenance,
  val overridden: Option[ConfigurationBinding[A, T]]
) {
  private[configuration] def _encoded_value: Consequence[ConfigurationValue] =
    parameter.codec.encode(value)
}

object ConfigurationBinding {
  def initial[A, T](
    candidate: ConfigurationBindingCandidate[A, T]
  ): Consequence[ConfigurationBinding[A, T]] =
    if (candidate == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.candidate"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else
      Consequence.success(
        new ConfigurationBinding(
          candidate.parameter,
          candidate.target,
          candidate.value,
          candidate.provenance,
          None
        )
      )

  def overrideWith[A, T](
    candidate: ConfigurationBindingCandidate[A, T],
    previous: ConfigurationBinding[A, T]
  ): Consequence[ConfigurationBinding[A, T]] =
    if (candidate == null || previous == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.override"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else if (!(candidate.parameter eq previous.parameter))
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.override.parameter"),
        Descriptor.Facet.Deviation(DeviationKind.Mismatch)
      )
    else if (candidate.parameter.id != previous.parameter.id)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.override.parameterId"),
        Descriptor.Facet.Deviation(DeviationKind.Mismatch)
      )
    else
      Consequence.success(
        new ConfigurationBinding(
          candidate.parameter,
          candidate.target,
          candidate.value,
          candidate.provenance,
          Some(previous)
        )
      )
}

final class ConfigurationBindingCandidates[T] private (
  val bindings: Vector[ConfigurationBindingCandidate[?, T]]
)

object ConfigurationBindingCandidates {
  private val _empty = new ConfigurationBindingCandidates[Nothing](Vector.empty)

  def empty[T]: ConfigurationBindingCandidates[T] =
    _empty.asInstanceOf[ConfigurationBindingCandidates[T]]

  def apply[T](): ConfigurationBindingCandidates[T] =
    empty

  def from[T](
    bindings: Vector[ConfigurationBindingCandidate[?, T]]
  ): Consequence[ConfigurationBindingCandidates[T]] =
    if (bindings == null || bindings.exists(_ == null))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("binding.candidates"))
    else
      Consequence.success(new ConfigurationBindingCandidates(bindings))
}

final class ConfigurationBindingCollection[T] private (
  private val _bindings: Map[CanonicalParameterId, ConfigurationBinding[?, T]]
) {
  private[configuration] def _bindings_for_trace: Vector[ConfigurationBinding[?, T]] =
    _bindings.values.toVector

  def binding[A](
    parameter: ConfigurationParameter[A]
  ): Consequence[Option[ConfigurationBinding[A, T]]] =
    if (parameter == null)
      Consequence.configurationInvalid(
        Descriptor.Facet.FieldPath("binding.lookup.parameter"),
        Descriptor.Facet.Deviation(DeviationKind.Absent)
      )
    else
      _bindings.get(parameter.id) match {
        case None => Consequence.success(None)
        case Some(binding) if binding.parameter.asInstanceOf[AnyRef] eq parameter.asInstanceOf[AnyRef] =>
          Consequence.success(Some(binding.asInstanceOf[ConfigurationBinding[A, T]]))
        case Some(_) =>
          Consequence.configurationInvalid(
            Descriptor.Facet.FieldPath("binding.lookup.parameter"),
            Descriptor.Facet.Deviation(DeviationKind.Mismatch)
          )
      }

  def value[A](
    parameter: ConfigurationParameter[A]
  ): Consequence[Option[A]] =
    binding(parameter) match {
      case Consequence.Success(Some(binding)) => Consequence.success(Some(binding.value))
      case Consequence.Success(None) => Consequence.success(None)
      case Consequence.Failure(conclusion) => Consequence.Failure(conclusion)
    }
}

object ConfigurationBindingCollection {
  private val _empty = new ConfigurationBindingCollection[Nothing](Map.empty)

  def empty[T]: ConfigurationBindingCollection[T] =
    _empty.asInstanceOf[ConfigurationBindingCollection[T]]

  def apply[T](): ConfigurationBindingCollection[T] =
    empty

  def from[T](
    bindings: Vector[ConfigurationBinding[?, T]]
  ): Consequence[ConfigurationBindingCollection[T]] =
    if (bindings == null || bindings.exists(_ == null))
      Consequence.configurationInvalid(Descriptor.Facet.FieldPath("binding.collection"))
    else {
      val ids = bindings.map(_.parameter.id)
      if (ids.distinct.size != ids.size)
        Consequence.configurationInvalid(
          Descriptor.Facet.FieldPath("binding.collection.parameterId"),
          Descriptor.Facet.Deviation(DeviationKind.Duplicate)
        )
      else
        Consequence.success(new ConfigurationBindingCollection(bindings.map(x => x.parameter.id -> x).toMap))
    }
}
