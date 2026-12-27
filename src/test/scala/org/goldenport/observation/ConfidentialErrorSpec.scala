package org.goldenport.observation

import java.net.URL
import cats.data.NonEmptyVector
import org.goldenport.{Conclusion, Consequence}
import org.goldenport.context.ExecutionContext
import org.goldenport.convert.{TemporalValueReader, ValueReader}
import org.goldenport.datatype.*
import org.goldenport.http.HttpRequest
import org.goldenport.protocol.{Argument, Request}
import org.goldenport.protocol.operation.OperationRequest
import org.goldenport.protocol.spec.*
import org.goldenport.record.Record
import org.goldenport.schema.*
import org.goldenport.value.BaseContent
import org.scalatest.GivenWhenThen
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
final class ConfidentialErrorSpec extends AnyWordSpec with Matchers with GivenWhenThen {
  private val _raw = "987654"

  private def _outputs(conclusion: Conclusion): Vector[String] = Vector(
    conclusion.print, conclusion.display, conclusion.show, conclusion.log, conclusion.toString,
    conclusion.observation.print, conclusion.observation.display, conclusion.observation.show,
    conclusion.cause.print, conclusion.cause.show, conclusion.toRecord.print,
    conclusion.toRecord.show, conclusion.toJsonString, conclusion.toYamlString,
    ObservationRender.warnMessage(conclusion.observation)
  )

  private def _should_hide(conclusion: Conclusion, raw: String = _raw): Unit = {
    _outputs(conclusion).foreach(_ should not include raw)
    conclusion.toRecord.toJsonStringC.isSuccess shouldBe true
  }

  private def _should_hide[A](result: Consequence[A]): Unit = result match {
    case Consequence.Failure(conclusion) => _should_hide(conclusion)
    case Consequence.Success(_) => fail("A failure is expected")
  }

  "A facet that holds a value" should {
    "keep the mask of a confidential value in every output of a Conclusion" in {
      Given("each facet kind that holds a value")
      val value = Confidential(BigDecimal(_raw), DataConfidentiality.Personal)
      val facets = Vector[Any => Descriptor.Facet](
        Descriptor.Facet.Value(_), Descriptor.Facet.Expected(_),
        Descriptor.Facet.Actual(_), Descriptor.Facet.Limit(_)
      ).flatMap(f => Vector(f(value), f(Vector(value)), f(Password(_raw)))) :+
        Descriptor.Facet.RecordData(Record.data("income" -> value))

      Then("the value is masked, and the structured output is written")
      facets.foreach { facet =>
        Vector(facet.display, facet.show, facet.log, facet.toString).foreach { text =>
          text should not include _raw
          text should include(Confidential.MASK)
        }
        _should_hide(Consequence.fail(Taxonomy.valueInvalid, facet).conclusion)
      }
    }

    "show an ordinary value as before" in {
      Given("ordinary values")
      Then("the text is unchanged")
      Descriptor.Facet.Actual(10).show shouldBe "actual:10"
      Descriptor.Facet.Expected(Vector("a", "b")).display shouldBe "expected:a,b"
    }
  }

  "An error of a reader" should {
    "hold personal input as a confidential value" in {
      Given("invalid input that contains a recognizable text")
      // Reading a LocalDate uses nothing of the context.
      given ExecutionContext = null.asInstanceOf[ExecutionContext]
      val results = Vector(
        EmailAddress.parse(_raw), PhoneNumber.parse(_raw + "x"), IpAddress.parse(_raw),
        Age.parse(_raw + "x"), summon[ValueReader[Age]].readC(_raw + "x"),
        summon[ValueReader[Age]].readC(_raw.toInt),
        summon[TemporalValueReader[java.time.LocalDate]].read(_raw)
      )
      Then("the input is not shown")
      results.foreach(_should_hide(_))
      And("the facet keeps it for explicit use")
      EmailAddress.parse(_raw) match {
        case Consequence.Failure(c) =>
          c.cause.descriptor.facets should contain(
            Descriptor.Facet.Value(Confidential(_raw, DataConfidentiality.Personal))
          )
        case _ => fail("A failure is expected")
      }
    }

    "hold a Record of unknown confidentiality by its keys" in {
      Given("a Record without the requested key")
      val result = Record.data("income" -> _raw).asC[String]("missing")
      Then("the keys are shown and the values are not")
      _should_hide(result)
      result.conclusion.show should include("income")
    }

    "leave headers and parameters of an HTTP request out" in {
      Given("a request with a credential")
      val request = HttpRequest.fromUrl(
        HttpRequest.GET, new URL("http://localhost/a/b"),
        query = Record.data("q" -> _raw), header = Record.data("Authorization" -> _raw)
      )
      Then("only the method and the path are kept")
      val conclusion = Conclusion.argumentMissingInput(request)
      _should_hide(conclusion)
      conclusion.toJsonString should include("GET /a/b")
    }
  }

  "An error of an Operation parameter" should {
    "follow the confidentiality of the parameter definition" in {
      Given("a constrained parameter and a value that violates the constraint")
      def _result_(domain: ValueDomain, confidentiality: DataConfidentiality): Consequence[OperationRequest] = {
        val parameter = ParameterDefinition(
          content = BaseContent.simple("income"),
          kind = ParameterDefinition.Kind.Argument,
          domain = domain,
          confidentiality = confidentiality
        )
        val operation = new OperationDefinition {
          val specification = OperationDefinition.Specification(
            name = "calculate",
            request = RequestDefinition(List(parameter)),
            response = ResponseDefinition.void
          )
          def createOperationRequest(req: Request): Consequence[OperationRequest] = {
            given Request = req
            resolveParameter(parameter).flatMap(_ => Consequence.failure("unexpected"))
          }
        }
        operation.createOperationRequest(Request(
          None, None, "calculate", List(Argument("income", "-" + _raw, None)), Nil, Nil))
      }

      val constrained = ValueDomain(XString, Multiplicity.One, Vector(Constraint.LengthLt(3)))
      val numeric = ValueDomain(XPositiveInteger, Multiplicity.One)

      Then("a personal value is masked and a public value is shown")
      Vector(constrained, numeric).foreach { domain =>
        _should_hide(_result_(domain, DataConfidentiality.Personal))
        val public = _result_(domain, DataConfidentiality.Public).conclusion
        public.cause.descriptor.show should include(_raw)
        public.cause.descriptor.show should include("argument:income")
      }
    }
  }

  extension [A](self: Consequence[A]) private def conclusion: Conclusion = self match {
    case Consequence.Failure(c) => c
    case Consequence.Success(_) => fail("A failure is expected")
  }
}
