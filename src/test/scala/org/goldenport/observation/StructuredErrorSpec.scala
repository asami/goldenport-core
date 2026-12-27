package org.goldenport.observation

import org.goldenport.Consequence
import org.goldenport.Conclusion
import org.goldenport.datatype.{Confidential, NonNegativeInt, PositiveInt}
import org.goldenport.id.UniversalId
import org.goldenport.schema.{Constraint, DataConfidentiality, DeviationKind, ValueRange}
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
class StructuredErrorSpec extends AnyWordSpec with Matchers {
  private final class SampleRuleId(value: String)
    extends UniversalId("sample", value, "rule")

  private def _conclusion(p: Consequence[?]): Conclusion = p match {
    case Consequence.Failure(c) => c
    case Consequence.Success(v) => fail(s"unexpected success: $v")
  }

  "ValueRange" should {
    "tell the kind of deviation at each bound" in {
      val closed = ValueRange.between(0, 150)
      closed.deviation(-1) shouldBe Some(DeviationKind.BelowMinimum)
      closed.deviation(0) shouldBe None
      closed.deviation(150) shouldBe None
      closed.deviation(151) shouldBe Some(DeviationKind.AboveMaximum)
      ValueRange.greaterThan(0).deviation(0) shouldBe Some(DeviationKind.BelowMinimum)
      ValueRange.lessThan(10).deviation(10) shouldBe Some(DeviationKind.AboveMaximum)
    }

    "take decimals and dates" in {
      ValueRange.atMost(BigDecimal("0.5")).deviation(BigDecimal("0.51")) shouldBe
        Some(DeviationKind.AboveMaximum)
      val day = java.time.LocalDate.of(2026, 12, 25)
      given Ordering[java.time.LocalDate] = Ordering.fromLessThan(_ isBefore _)
      ValueRange.atLeast(day).deviation(day.minusDays(1)) shouldBe Some(DeviationKind.BelowMinimum)
    }

    "use the measure for the kind of deviation" in {
      val length = ValueRange.between(1, 3).copy(measure = ValueRange.Measure.Length)
      length.deviation(0) shouldBe Some(DeviationKind.TooShort)
      length.deviation(4) shouldBe Some(DeviationKind.TooLong)
    }

    "print the interval and mask confidential bounds" in {
      ValueRange.between(0, 150).print shouldBe "[0,150]"
      ValueRange.greaterThan(1).print shouldBe "(1,*)"
      val masked = ValueRange.atMost(4321).map(Confidential(_))
      masked.display should not include "4321"
      Descriptor.Facet.Range(masked).toRecord.toJsonString should not include "4321"
    }
  }

  "A structured error" should {
    "carry the range and the deviation of an argument" in {
      val c = _conclusion(Consequence.argumentOutOfRange("age", ValueRange.between(0, 150), 200))
      c.observation.taxonomy shouldBe Taxonomy.argumentInvalid
      c.cause.kind shouldBe Some(Cause.Kind.Limit)
      c.cause.getRange shouldBe Some(ValueRange.between(0, 150))
      c.cause.getDeviations shouldBe Vector(DeviationKind.AboveMaximum)
      c.cause.getMessage shouldBe None
      c.displayMessage should include ("range:[0,150]")
      c.displayMessage should include ("deviation:above_maximum")
    }

    "mask the actual value and keep the deviation" in {
      val c = _conclusion(
        Consequence.valueOutOfRange(ValueRange.atMost(100), 4321, DataConfidentiality.Sensitive)
      )
      c.cause.getDeviations shouldBe Vector(DeviationKind.AboveMaximum)
      c.toJsonString should not include "4321"
      c.displayMessage should not include "4321"
      c.toJsonString should include ("above_maximum")
    }

    "record the position of the caller" in {
      val c = _conclusion(Consequence.stateConflict(Descriptor.Facet.State("closed")))
      c.observation.taxonomy shouldBe Taxonomy.stateConflict
      c.toJsonString should include ("StructuredErrorSpec.scala")
    }

    "keep the web code of the message form" in {
      val facet = Descriptor.Facet.Name("x")
      _conclusion(Consequence.securityPermissionDenied(facet)).status.webCode.code shouldBe 403
      _conclusion(Consequence.securityAuthenticationRequired(facet)).status.webCode.code shouldBe 401
      _conclusion(Consequence.serviceUnavailable(facet)).status.webCode.code shouldBe 503
      _conclusion(Consequence.entityNotFound(facet)).status.webCode.code shouldBe 404
      _conclusion(Consequence.operationInvalid(facet)).status shouldBe
        _conclusion(Consequence.operationInvalid("x")).status
    }
  }

  "A rule violation" should {
    "identify the rule by its id, path and version" in {
      val id = new SampleRuleId("capacity")
      val c = _conclusion(
        Consequence.ruleViolation(
          Definition.rule(id, Vector("event-component", "registration", "within-capacity"), Some("2")),
          Descriptor.Facet.Deviation(DeviationKind.AboveMaximum)
        )
      )
      c.status.webCode.code shouldBe 400
      c.cause.kind shouldBe Some(Cause.Kind.Policy)
      c.cause.getRules.flatMap(_.id) shouldBe Vector(id)
      val json = c.toJsonString
      json should include (id.value)
      json should include ("/event-component/registration/within-capacity")
    }

    "be distinct from a rule that could not be evaluated" in {
      val rule = Definition.rule(new SampleRuleId("capacity"), Vector("registration", "capacity"))
      val c = _conclusion(
        Consequence.valueInvalid(
          Descriptor.Facet.Definitions(rule),
          Descriptor.Facet.Deviation(DeviationKind.Absent)
        )
      )
      c.cause.getRules shouldBe Vector(rule)
      c.cause.kind shouldBe None
    }

    "reject a definition without an id and a path, and an invalid segment" in {
      an[IllegalArgumentException] should be thrownBy Definition(Definition.Kind.Rule)
      an[IllegalArgumentException] should be thrownBy Definition.function(Vector("a/b"))
      an[IllegalArgumentException] should be thrownBy Definition.function(Vector(""))
    }
  }

  "A described error" should {
    "present its facets instead of the message of the exception" in {
      val e = new IllegalStateException("raw detail")
      val described = _conclusion(
        Consequence.resourceInvalid[Int](Descriptor.Facet.Reason("archive-is-unreadable"), Descriptor.Facet.Exception(e))
      )
      described.displayMessage should include("archive-is-unreadable")
      described.getException shouldBe Some(e)
      _conclusion(Consequence.resourceInvalid[Int](Descriptor.Facet.Exception(e))).displayMessage shouldBe "raw detail"
    }
  }

  "Several errors" should {
    val a = _conclusion(Consequence.argumentMissing("a"))
    val b = _conclusion(Consequence.argumentOutOfRange("b", ValueRange.atMost(1), 2))
    val c = _conclusion(Consequence.argumentMissing("c"))

    "all be present when they are found side by side" in {
      val combined = _conclusion(
        Consequence.Failure[Int](a).zip(Consequence.Failure[Int](b)).zip(Consequence.Failure[Int](c))
      )
      combined.errors shouldBe Vector(a, b, c)
      combined.overwritten shouldBe empty
      combined.withSourcePosition(SourcePosition("x", 1, 1)).errors shouldBe Vector(a, b, c)
      combined.displayMessage shouldBe Vector(a, b, c).map(_.displayMessage).mkString("; ")
      io.circe.parser.parse(combined.toJsonString).toOption
        .flatMap(_.hcursor.downField("parallel").values).map(_.size) shouldBe Some(3)
    }

    "leave only the last one when it overwrites the others" in {
      val overwritten = b.copy(previous = Some(a))
      overwritten.errors.map(_.observation) shouldBe Vector(b.observation)
      val recovered = _conclusion(
        Consequence.Failure[Int](a ++ b).recoverWith(_ => Consequence.Failure(c))
      )
      recovered.errors.map(_.observation) shouldBe Vector(c.observation)
      recovered.causes.size shouldBe 3
      recovered.overwritten.map(_.observation.cause) shouldBe Vector(a, b).map(_.observation.cause)
      (a ++ b).copy(observation = c.observation).errors.map(_.observation) shouldBe Vector(c.observation)
    }

    "keep the last one of each history when histories are found side by side" in {
      val combined = b.copy(previous = Some(a)) ++ c
      combined.errors.map(_.observation) shouldBe Vector(b, c).map(_.observation)
      combined.overwritten.map(_.observation) shouldBe Vector(a.observation)
    }
  }

  "Constraint" should {
    "give the common range and the deviation" in {
      val constraints = Vector(Constraint.MinInclusive(1), Constraint.MaxExclusive(10))
      Constraint.range(constraints).map(_.print) shouldBe Some("[1,10)")
      constraints.flatMap(_.deviation(BigInt(10))) shouldBe Vector(DeviationKind.AboveMaximum)
      constraints.flatMap(_.deviation("x")).distinct shouldBe Vector(DeviationKind.TypeMismatch)
      Constraint.LengthLe(3).deviation("abcd") shouldBe Some(DeviationKind.TooLong)
      Constraint.Enum(Set("a")).deviation("b") shouldBe Some(DeviationKind.NotAllowed)
    }
  }

  "Integer data types" should {
    "accept a value in the range and reject one outside it" in {
      PositiveInt.Instance(1).value shouldBe 1
      NonNegativeInt.Instance(0).value shouldBe 0
      an[IllegalArgumentException] should be thrownBy PositiveInt.Instance(0)
      an[IllegalArgumentException] should be thrownBy NonNegativeInt.Instance(-1)
    }
  }
}
