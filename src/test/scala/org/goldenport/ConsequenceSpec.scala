package org.goldenport

import scala.language.strictEquality
import java.time.Instant

import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckDrivenPropertyChecks
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.GivenWhenThen
import org.scalacheck.Gen
import cats.data.NonEmptyVector
import org.goldenport.conclusion.{Disposition, Interpretation}
import org.goldenport.datatype.I18nMessage
import org.goldenport.observation.Descriptor
import org.goldenport.observation.Observation
import org.goldenport.observation.Taxonomy
import org.goldenport.observation.Cause
import org.goldenport.observation.Severity
// import org.goldenport.observation.Agent
// import org.goldenport.observation.Cause
// import org.goldenport.observation.CauseKind
// import org.goldenport.observation.Descriptor
// import org.goldenport.observation.Handler
// import org.goldenport.observation.Observation
// import org.goldenport.observation.Phenomenon
// import org.goldenport.observation.Resource
// import org.goldenport.observation.Severity
// import org.goldenport.observation.Strategy
// import org.goldenport.observation.Subject
// import org.goldenport.observation.SystemLocation

/*
 * @since   Dec. 22, 2025
 *  version Dec. 30, 2025
 *  version Jan. 27, 2026
 *  version Apr. 25, 2026
 *  version May. 11, 2026
 * @version Jul.  5, 2026
 * @author  ASAMI, Tomoharu
 */
class ConsequenceSpec extends AnyWordSpec
  with ScalaCheckDrivenPropertyChecks
  with GivenWhenThen
  with Matchers {

  private given _conclusion_equality: CanEqual[Conclusion, Conclusion] = CanEqual.derived
  private given _status_equality: CanEqual[Conclusion.Status, Conclusion.Status] = CanEqual.derived
  private given _taxonomy_equality: CanEqual[Taxonomy, Taxonomy] = CanEqual.derived
  private given _severity_equality: CanEqual[Severity, Severity] = CanEqual.derived
  private given _interpretation_equality: CanEqual[Interpretation, Interpretation] = CanEqual.derived
  private given _disposition_equality: CanEqual[Disposition, Disposition] = CanEqual.derived
  private given _throwable_equality: CanEqual[Throwable, Throwable] = CanEqual.derived
  private given _cause_kind_equality: CanEqual[Cause.Kind, Cause.Kind] = CanEqual.derived
  private given _consequence_equality[A](using CanEqual[A, A]): CanEqual[Consequence[A], Consequence[A]] = CanEqual.derived

  // ------------------------------------------------------------------
  // Helpers (test-local, explicit)
  // ------------------------------------------------------------------

  def ok[A](a: A): Consequence[A] =
    Consequence.Success(a)

  def ng(label: String): Consequence[Nothing] =
    Consequence.Failure(Conclusion.simple(label))
  // def ng(label: String): Consequence[Nothing] =
  //   Consequence.Failure(
  //     Conclusion(
  //       status = Conclusion.Status(
  //         webCode = Conclusion.WebCode.BadRequest
  //       ),
  //       observation = _observation(label),
  //       previous = None
  //     )
  //   )

  // private def _observation(label: String): Observation =
  //   Observation.argumentInvalid(label)

  // private def _observation(label: String): Observation =
  //   Observation(
  //     phenomenon = Phenomenon.Rejection,
  //     causeKind = CauseKind.Fault,
  //     cause = Some(Cause.ValidationError),
  //     severity = Severity.Error,
  //     strategy = Strategy.Manual,
  //     handler = Handler.EndUser,
  //     timestamp = Instant.EPOCH,
  //     subject = Subject.User,
  //     `object` = Resource.Unknown,
  //     agent = Agent.System,
  //     location = SystemLocation(None),
  //     traceId = None,
  //     spanId = None,
  //     descriptor = Descriptor(),
  //     message = Some(I18nMessage(label)),
  //     exception = None,
  //     properties = Map.empty
  //   )

  "Consequence" should {
    "recover failures while preserving causal history" which {
      "preserves Success without evaluating either recovery callback" in {
        Given("a successful consequence")
        val original = Consequence.Success(42)

        When("either recovery operation is applied")
        val preserving = original.recoverWith(_ => fail("unexpected recovery"))
        val replacing = original.recoverWithReplacingConclusion(_ => fail("unexpected replacement"))

        Then("the same Success instance is returned")
        (preserving eq original) shouldBe true
        (replacing eq original) shouldBe true
      }

      "preserves successful recovery and invokes each callback once" in {
        forAll { (value: Int) =>
          Given("a failure and a successful recovery")
          val original = Consequence.Failure[Int](Conclusion.argumentMissing("input"))
          val recovered = Consequence.Success(value)
          var calls = 0

          When("each recovery operation evaluates its callback")
          val preserving = original.recoverWith { _ => calls += 1; recovered }
          val replacing = original.recoverWithReplacingConclusion { _ => calls += 1; recovered }

          Then("both return the callback's Success unchanged")
          (preserving eq recovered) shouldBe true
          (replacing eq recovered) shouldBe true
          calls shouldBe 2
        }
      }

      "retains the returned outer classification and its own severity and disposition" in {
        forAll(Gen.oneOf(None, Some(Severity.Warn), Some(Severity.Info))) { severity =>
          Given("a severe original failure and a differently classified recovery failure")
          val originalbase = Conclusion.stateInvalid("original")
          val original = originalbase.copy(
            observation = originalbase.observation.withSeverity(Some(Severity.Fatal))
          )
          val recovered = Conclusion.argumentMissing("input").copy(
            status = Conclusion.Status(Some(17L), Some("recovery")),
            observation = Conclusion.argumentMissing("input").observation.withSeverity(severity),
            interpretation = Interpretation.domainFailure,
            disposition = Disposition.fix
          )

          When("recovery fails")
          val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith { received =>
            (received eq original) shouldBe true
            Consequence.Failure(recovered)
          })

          Then("the original cause precedes the returned outer failure without severity promotion")
          result.causes.map(_.displayMessage) shouldBe List(original.displayMessage, recovered.displayMessage)
          result.previous.exists(_ eq original) shouldBe true
          (result.observation eq recovered.observation) shouldBe true
          result.status shouldBe recovered.status
          result.observation.taxonomy shouldBe recovered.observation.taxonomy
          result.observation.severity shouldBe severity
          result.interpretation shouldBe recovered.interpretation
          result.disposition shouldBe recovered.disposition
        }
      }

      "keeps complete original and recovery chains in causal order" in {
        forAll(Gen.choose(1, 12), Gen.choose(1, 12)) { (originalsize, recoverysize) =>
          Given("two independent causal histories")
          val originalmessages = Vector.tabulate(originalsize)(i => s"original-$i")
          val recoverymessages = Vector.tabulate(recoverysize)(i => s"recovery-$i")
          val original = _chain(originalmessages.map(Conclusion.simple))
          val recovered = _chain(recoverymessages.map(Conclusion.simple))

          When("recovery returns the second failure chain")
          val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

          Then("every original cause precedes every recovery cause")
          result.causes.map(_.displayMessage).toVector shouldBe originalmessages ++ recoverymessages
        }
      }

      "preserves pass-through and a fully prelinked recovery without duplicate causes" in {
        Given("an original history and a recovery already linking it")
        val original = _chain(Vector(Conclusion.simple("root"), Conclusion.simple("original")))
        val recovered = Conclusion.operationInvalid("recovery").copy(previous = Some(original))

        When("the callback returns the original or the prelinked recovery")
        val passthrough = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(c => Consequence.Failure(c)))
        val prelinked = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

        Then("both conclusions remain the same instances with their existing history")
        (passthrough eq original) shouldBe true
        (prelinked eq recovered) shouldBe true
        prelinked.causes.size shouldBe 3
      }

      "retains partially shared ancestry once before the original and recovery branches" in {
        forAll(Gen.choose(1, 12)) { sharedsize =>
          Given("an original failure and a recovery sharing their oldest history")
          val messages = Vector.tabulate(sharedsize)(i => s"shared-$i")
          val shared = _chain(messages.map(Conclusion.simple))
          val original = Conclusion.simple("original").copy(previous = Some(shared))
          val recovered = Conclusion.simple("recovery").copy(previous = Some(shared))

          When("the partially prelinked recovery fails")
          val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

          Then("the shared ancestry occurs once in original-before-recovery order")
          result.causes.map(_.displayMessage).toVector shouldBe messages ++ Vector("original", "recovery")
          result.previous.exists(_ eq original) shouldBe true
        }
      }

      "retains independent equal-valued conclusions as distinct causes" in {
        Given("two distinct conclusions with equal values")
        val original = Conclusion.simple("same")
        val recovered = original.copy()
        recovered shouldBe original
        (recovered eq original) shouldBe false

        When("the second equal-valued failure is returned by recovery")
        val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

        Then("both causes remain present")
        result.causes.map(_.displayMessage) shouldBe List("same", "same")
        result.previous.exists(_ eq original) shouldBe true
      }

      "retains the original beside a reclassified copy while sharing its ancestry once" in {
        Given("a reclassified copy which keeps the original's previous link")
        val root = Conclusion.simple("root")
        val original = Conclusion.stateInvalid("original", previous = Some(root))
        val reclassified = original.copy(observation = Conclusion.argumentMissing("input").observation)

        When("the callback returns the reclassified copy")
        val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(reclassified)))

        Then("the original and its reclassification remain separate causes after their shared root")
        result.causes.map(_.displayMessage) shouldBe List(root.displayMessage, original.displayMessage, reclassified.displayMessage)
        result.previous.exists(_ eq original) shouldBe true
        result.observation.taxonomy shouldBe reclassified.observation.taxonomy
      }

      "recognizes an original oldest cause retained by explicit aggregation" in {
        Given("an explicitly aggregated history retaining the original as its oldest cause")
        val original = Conclusion.simple("original")
        val recovered = original ++ Conclusion.simple("recovery")

        When("preserving recovery returns that aggregated history")
        val preserving = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

        Then("the shared original occurs once and the complete history is unchanged")
        recovered.previous.exists(_ eq original) shouldBe true
        (preserving eq recovered) shouldBe true
        preserving.causes.map(_.displayMessage) shouldBe List("original", "recovery")
      }

      "treats linked causes copied by explicit aggregation as distinct from the original instance" in {
        Given("an aggregated history sharing the root but containing a copy of the linked original")
        val root = Conclusion.simple("root")
        val original = Conclusion.simple("original").copy(previous = Some(root))
        val recovered = original ++ Conclusion.simple("recovery")

        When("preserving recovery returns that aggregated history")
        val preserving = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(recovered)))

        Then("reference identity does not deduplicate aggregation's copied cause")
        recovered.previous.exists(_ eq original) shouldBe false
        recovered.previous.flatMap(_.previous).exists(_ eq root) shouldBe true
        preserving.causes.map(_.displayMessage) shouldBe List("root", "original", "original", "recovery")

        When("explicit replacement returns the same aggregated history")
        val replacing = _failure_conclusion(Consequence.Failure[Int](original).recoverWithReplacingConclusion(_ => Consequence.Failure(recovered)))

        Then("the already aggregated history is preserved unchanged")
        (replacing eq recovered) shouldBe true
        replacing.causes.map(_.displayMessage) shouldBe List("root", "original", "recovery")
      }

      "keeps a returned strict ancestor outermost and includes each other original cause once" in {
        Given("a history whose ancestor is returned as the recovery failure")
        val root = Conclusion.simple("root")
        val ancestor = Conclusion.simple("ancestor").copy(previous = Some(root))
        val original = Conclusion.simple("original").copy(previous = Some(ancestor))

        When("recovery returns that ancestor")
        val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => Consequence.Failure(ancestor)))

        Then("the returned ancestor is outermost while the remaining original causes keep their order")
        result.causes.map(_.displayMessage) shouldBe List("root", "original", "ancestor")
        (result.observation eq ancestor.observation) shouldBe true
      }

      "normalizes NonFatal callback exceptions and links the original history" in {
        Given("a failure and a callback throwing a NonFatal exception")
        val original = _chain(Vector(Conclusion.simple("root"), Conclusion.simple("original")))
        val error = new IllegalStateException("recovery threw")
        val expected = _failure_conclusion(Consequence.run[Int](throw error))

        When("the callback throws during recovery")
        val result = _failure_conclusion(Consequence.Failure[Int](original).recoverWith(_ => throw error))

        Then("run's normalized failure remains outermost with the original history")
        result.getException shouldBe Some(error)
        result.observation.taxonomy shouldBe expected.observation.taxonomy
        result.observation.severity shouldBe expected.observation.severity
        result.interpretation shouldBe expected.interpretation
        result.disposition shouldBe expected.disposition
        result.previous.exists(_ eq original) shouldBe true
        result.causes.size shouldBe 3
      }

      "propagates callback exceptions excluded by NonFatal for either operation" in {
        Given("an interrupted callback excluded by the run exception policy")
        val original = Consequence.Failure[Int](Conclusion.argumentMissing("input"))
        val error = new InterruptedException("stop")

        When("either recovery callback throws it")
        val preserving = intercept[InterruptedException](original.recoverWith(_ => throw error))
        val replacing = intercept[InterruptedException](original.recoverWithReplacingConclusion(_ => throw error))

        Then("the same exception propagates")
        (preserving eq error) shouldBe true
        (replacing eq error) shouldBe true
      }
    }

    "replace a recovery conclusion explicitly" which {
      "returns the callback's failure unchanged without adding original history" in {
        Given("an original failure and an independent recovery history")
        val original = Conclusion.simple("original")
        val recovered = _chain(Vector(Conclusion.simple("recovery-root"), Conclusion.simple("recovery")))
        val failure = Consequence.Failure[Int](recovered)

        When("explicit replacement returns a failure")
        val result = Consequence.Failure[Int](original).recoverWithReplacingConclusion(_ => failure)

        Then("the exact returned failure and only its own history remain")
        (result eq failure) shouldBe true
        _failure_conclusion(result).causes.map(_.displayMessage) shouldBe List("recovery-root", "recovery")
      }

      "normalizes callback exceptions without attaching the original failure" in {
        Given("an original failure and a throwing replacement callback")
        val original = Consequence.Failure[Int](Conclusion.simple("original"))
        val error = new IllegalStateException("replacement threw")

        When("explicit replacement throws a NonFatal exception")
        val result = _failure_conclusion(original.recoverWithReplacingConclusion(_ => throw error))

        Then("only the normalized exception failure remains")
        result.getException shouldBe Some(error)
        result.previous shouldBe None
        result.causes.size shouldBe 1
      }
    }

    "expose isFaillure as the inverse of isSuccess" in {
      ok(1).isSuccess shouldBe true
      ok(1).isFaillure shouldBe false
      ng("A").isSuccess shouldBe false
      ng("A").isFaillure shouldBe true
    }

    "convert primitive text values for generated CML builders" in {
      Consequence.toBoolean("true") shouldBe Consequence.Success(true)
      Consequence.toInt("12") shouldBe Consequence.Success(12)
      Consequence.toLong("12345678900") shouldBe Consequence.Success(12345678900L)
      Consequence.toFloat("1.25") shouldBe Consequence.Success(1.25f)
      Consequence.toDouble("35.61178333") shouldBe Consequence.Success(35.61178333d)
      Consequence.toInteger("12345678901234567890") shouldBe Consequence.Success(BigInt("12345678901234567890"))
      Consequence.toDecimal("123.456") shouldBe Consequence.Success(BigDecimal("123.456"))
      Consequence.toDouble("not-a-double") shouldBe a[Consequence.Failure[?]]
    }

    "when used in validation style (applicative composition)" should {
      "combine independent results using zip" should {
        "return Success when both sides succeed" in {
          val r =
            ok(1).zip(ok(2))

          r.shouldBe(Consequence.Success((1, 2)))
        }
        "return Failure if the left side fails" in {
          val r =
            ng("A").zip(ok(1))

          r match {
            case Consequence.Failure(_) => succeed
            case _ => fail("expected Failure")
          }
        }
        "return Failure if the right side fails" in {
          val r =
            ok(1).zip(ng("B"))

          r match {
            case Consequence.Failure(_) => succeed
            case _ => fail("expected Failure")
          }
        }
        "aggregate failures when both sides fail" in {
          val r =
            ng("A").zip(ng("B"))

          val c = r match {
            case Consequence.Failure(conclusion) => conclusion
            case _ => fail("expected Failure")
          }
          c.causes.map(_.displayMessage).shouldBe(Seq("A", "B"))
        }
      }
      "combine three independent validations using zip3" should {
        "return Success when all three succeed" in {
          val r =
            Consequence.zip3(
              ok(1),
              ok(2),
              ok(3)
            )

          r.shouldBe(Consequence.Success((1, 2, 3)))
        }
        "collect all failures from three inputs" in {
          val r =
            Consequence.zip3(
              ng("A"),
              ok(2),
              ng("C")
            )

          val c = r match {
            case Consequence.Failure(conclusion) => conclusion
            case _ => fail("expected Failure")
          }
          c.causes.map(_.displayMessage).shouldBe(Seq("A", "C"))
        }
      }
      "combine an arbitrary number of validations using zipN" should {
        "collect all failures without short-circuiting" in {
          val r =
            Consequence.zipN(
              Seq(
                ng("A"),
                ok(2),
                ng("C"),
                ng("D")
              )
            )

          val c = r match {
            case Consequence.Failure(conclusion) => conclusion
            case _ => fail("expected Failure")
          }
          c.causes.map(_.displayMessage).shouldBe(Seq("A", "C", "D"))
        }
        "preserve the input order of observations in failures" in {
          val r =
            Consequence.zipN(
              Seq(
                ng("first"),
                ng("second"),
                ng("third")
              )
            )

          val c = r match {
            case Consequence.Failure(conclusion) => conclusion
            case _ => fail("expected Failure")
          }
          c.causes.map(_.displayMessage).shouldBe(Seq("first", "second", "third"))
        }
      }
    }

    "with ValidatedBuilder" should {
      "return Success when all reads succeed" in {
        val result = Consequence.ValidatedBuilder.run { builder =>
          val a = builder.read(ok(1))
          val b = builder.read(ok(2))
          builder.build {
            a.value + b.value
          }
        }

        result.shouldBe(Consequence.Success(3))
      }
      "accumulate multiple failures instead of stopping at the first failure" in {
        val result = Consequence.ValidatedBuilder.run { builder =>
          val a = builder.read[Int](ng("A"))
          val b = builder.read(ok(2))
          val c = builder.read[Int](ng("C"))
          builder.build {
            a.value + b.value + c.value
          }
        }

        val conclusion = _failure_conclusion(result)
        conclusion.causes.map(_.displayMessage).shouldBe(Seq("A", "C"))
      }
      "not evaluate build body when any read failed" in {
        var evaluated = false

        val result = Consequence.ValidatedBuilder.run { builder =>
          val a = builder.read[Int](ng("A"))
          builder.build {
            evaluated = true
            a.value
          }
        }

        result shouldBe a[Consequence.Failure[?]]
        evaluated.shouldBe(false)
      }
      "preserve aggregated failure cause order" in {
        val result = Consequence.ValidatedBuilder.run { builder =>
          val a = builder.read[Int](ng("first"))
          val b = builder.read[Int](ng("second"))
          val c = builder.read[Int](ng("third"))
          builder.build {
            Seq(a.value, b.value, c.value)
          }
        }

        val conclusion = _failure_conclusion(result)
        conclusion.causes.map(_.displayMessage).shouldBe(Seq("first", "second", "third"))
      }
    }

    "as a design constraint" should {
      "not use flatMap for validation style" in {
        // This test is documentary:
        // If flatMap were used, only the first failure would be visible.
        // zip / zipN MUST be used for validation.
        succeed
      }
    }

    "when reporting a missing operation input" should {
      "represent the result as an argument-missing failure with an input facet" in {
        val result =
          Consequence.argumentMissingInput("body")

        val conclusion = _failure_conclusion(result)
        conclusion.observation.taxonomy.shouldBe(Taxonomy.argumentMissing)
        conclusion.observation.cause.descriptor.facets.should(contain(
          Descriptor.Facet.Input(name = Some("body"))
        ))
      }

      "represent missing argv input as an argument-missing failure with args facet" in {
        val args = Seq("--service", "notice")
        val result =
          Consequence.argumentMissingInput(args)

        val conclusion = _failure_conclusion(result)
        conclusion.observation.taxonomy.shouldBe(Taxonomy.argumentMissing)
        conclusion.observation.cause.descriptor.facets.should(contain(
          Descriptor.Facet.Args(args)
        ))
      }
    }

    "build semantic state invalid failures with a previous conclusion link" in {
      val previous = Conclusion.resourceNotFound(
        Descriptor.Facet.Resource(
          Descriptor.Facet.Resource.Kind.File,
          java.net.URI.create("file:/tmp/missing-payload")
        ),
        Seq(Descriptor.Facet.Key("blob-storage-key"))
      )

      val result = Consequence.stateInvalid[Unit](
        "managed metadata points at missing payload",
        Seq(
          Descriptor.Facet.Id("blob-1"),
          Descriptor.Facet.State("managed-payload-missing")
        ),
        previous
      )

      val conclusion = result match {
        case Consequence.Failure(c) => c
        case _ => fail("expected Failure")
      }
      conclusion.observation.taxonomy shouldBe Taxonomy.stateInvalid
      conclusion.observation.cause.kind shouldBe Some(Cause.Kind.Inconsistency)
      conclusion.previous shouldBe Some(previous)
      conclusion.toRecord.getAny("previous") should not be empty
    }

    "build semantic resource failures with cause kind and facets" in {
      val result = Consequence.resourceInvalid[Unit](
        "Static Form layout lacks content slot",
        Cause.Kind.Inconsistency,
        Seq(
          Descriptor.Facet.Resource(
            Descriptor.Facet.Resource.Kind.File,
            java.net.URI.create("file:/web/WEB-INF/layouts/default.html")
          ),
          Descriptor.Facet.Name("default")
        )
      )

      val conclusion = result match {
        case Consequence.Failure(c) => c
        case _ => fail("expected Failure")
      }
      conclusion.observation.taxonomy shouldBe Taxonomy.resourceInvalid
      conclusion.observation.cause.kind shouldBe Some(Cause.Kind.Inconsistency)
      conclusion.observation.cause.descriptor.getMessage shouldBe Some("Static Form layout lacks content slot")
      conclusion.observation.cause.descriptor.facets.exists {
        case Descriptor.Facet.Name("default") => true
        case _ => false
      } shouldBe true
    }

    "build semantic not-found failures with facets without overriding not-found taxonomy" in {
      val result = Consequence.resourceNotFound[Unit](
        "blob not found: missing",
        Seq(
          Descriptor.Facet.Name("blob"),
          Descriptor.Facet.Id("missing")
        )
      )

      val conclusion = _failure_conclusion(result)
      conclusion.observation.taxonomy shouldBe Taxonomy.resourceNotFound
      conclusion.observation.cause.kind shouldBe None
      conclusion.observation.cause.descriptor.getMessage shouldBe Some("blob not found: missing")
      conclusion.observation.cause.descriptor.facets should contain (Descriptor.Facet.Name("blob"))
      conclusion.observation.cause.descriptor.facets should contain (Descriptor.Facet.Id("missing"))
    }

    "build semantic operation failures with previous conclusion links" in {
      val previous = Conclusion.serviceProviderNotFound(
        "job-service",
        Seq(Descriptor.Facet.Service("job"))
      )
      val result = Consequence.operationInvalid[Unit](
        "job.control",
        Cause.Kind.Guard,
        Seq(Descriptor.Facet.State("cancelled")),
        Some(previous)
      )

      val conclusion = _failure_conclusion(result)
      conclusion.observation.taxonomy shouldBe Taxonomy.operationInvalid
      conclusion.observation.cause.kind shouldBe Some(Cause.Kind.Guard)
      conclusion.previous shouldBe Some(previous)
    }
  }

  private def _failure_conclusion[A](p: Consequence[A]): Conclusion =
    p match {
      case Consequence.Failure(conclusion) => conclusion
      case _ => fail("expected Failure")
    }

  private def _chain(conclusions: Vector[Conclusion]): Conclusion =
    conclusions.reduceLeft((previous, current) => current.copy(previous = Some(previous)))
}
