package org.goldenport

import scala.language.strictEquality
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckDrivenPropertyChecks
import org.scalatest.GivenWhenThen
import org.scalacheck.Gen
import org.goldenport.observation.Severity

/*
 * @since   Dec. 22, 2025
 * @version Dec. 25, 2025
 * @author  ASAMI, Tomoharu
 */
class ConclusionSpec extends AnyWordSpec
  with ScalaCheckDrivenPropertyChecks
  with GivenWhenThen
  with Matchers {

  private given _conclusion_equality: CanEqual[Conclusion, Conclusion] = CanEqual.derived
  private given _status_equality: CanEqual[Conclusion.Status, Conclusion.Status] = CanEqual.derived
  private given _taxonomy_equality: CanEqual[org.goldenport.observation.Taxonomy, org.goldenport.observation.Taxonomy] = CanEqual.derived
  private given _severity_equality: CanEqual[Severity, Severity] = CanEqual.derived
  private given _interpretation_equality: CanEqual[org.goldenport.conclusion.Interpretation, org.goldenport.conclusion.Interpretation] = CanEqual.derived
  private given _disposition_equality: CanEqual[org.goldenport.conclusion.Disposition, org.goldenport.conclusion.Disposition] = CanEqual.derived

  "Conclusion" should {
    "aggregate failures separately from recovery linking" which {
      "keep combine and ++ severity promotion and the right outer classification" in {
        val severitygen = Gen.option(Gen.oneOf(Severity.values.toVector))
        forAll(severitygen, severitygen) { (leftseverity, rightseverity) =>
          Given("two failures with independently selected severities")
          val leftbase = Conclusion.stateInvalid("left")
          val rightbase = Conclusion.argumentMissing("right")
          val left = leftbase.copy(observation = leftbase.observation.copy(
            assessment = leftbase.observation.assessment.copy(severity = leftseverity)
          ))
          val right = rightbase.copy(observation = rightbase.observation.copy(
            assessment = rightbase.observation.assessment.copy(severity = rightseverity)
          ))

          When("the failures are aggregated through either API")
          val combined = Conclusion.combine(left, right)
          val symbolic = left ++ right

          Then("aggregation still promotes severity while retaining the right classification")
          val expected = Vector(leftseverity, rightseverity).flatten.reduceOption(Severity.max)
          combined.observation.severity shouldBe expected
          symbolic shouldBe combined
          combined.causes.map(_.displayMessage) shouldBe List(left.displayMessage, right.displayMessage)
          combined.observation.taxonomy shouldBe right.observation.taxonomy
          combined.status shouldBe right.status
          combined.interpretation shouldBe right.interpretation
          combined.disposition shouldBe right.disposition
          left.observation.severity shouldBe leftseverity
          right.observation.severity shouldBe rightseverity
        }
      }

      "preserve duplicate causes even when aggregating the same conclusion instance" in {
        Given("one failure instance supplied twice for aggregation")
        val original = Conclusion.argumentMissing("input")

        When("the same conclusion is aggregated twice")
        val result = original ++ original

        Then("aggregation retains both occurrences rather than applying recovery overlap rules")
        result.causes.map(_.displayMessage) shouldBe List(original.displayMessage, original.displayMessage)
      }

      "concatenate complete histories in order without mutating either chain" in {
        forAll(Gen.choose(1, 12), Gen.choose(1, 12)) { (leftsize, rightsize) =>
          Given("two ordered failure histories")
          val leftmessages = Vector.tabulate(leftsize)(i => s"left-$i")
          val rightmessages = Vector.tabulate(rightsize)(i => s"right-$i")
          val left = _chain(leftmessages)
          val right = _chain(rightmessages)

          When("the histories are aggregated")
          val result = left ++ right

          Then("both histories remain intact in left-to-right order")
          result.causes.map(_.displayMessage).toVector shouldBe leftmessages ++ rightmessages
          left.causes.map(_.displayMessage).toVector shouldBe leftmessages
          right.causes.map(_.displayMessage).toVector shouldBe rightmessages
        }
      }
    }

    "satisfy basic properties" in {
      pending
    }

    "preserve invariants" in {
      pending
    }
  }

  private def _chain(messages: Vector[String]): Conclusion =
    messages.map(Conclusion.simple).reduceLeft((previous, current) => current.copy(previous = Some(previous)))
}
