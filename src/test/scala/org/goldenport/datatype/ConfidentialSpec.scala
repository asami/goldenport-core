package org.goldenport.datatype

import cats.data.NonEmptyVector
import io.circe.syntax.*
import org.goldenport.Consequence
import org.goldenport.convert.ExternalValueEncoder
import org.goldenport.record.Record
import org.goldenport.record.io.RecordEncoder
import org.goldenport.schema.DataConfidentiality
import org.goldenport.text.Presentable
import org.goldenport.text.tc.Present
import org.scalatest.GivenWhenThen
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
final class ConfidentialSpec extends AnyWordSpec with Matchers with GivenWhenThen {
  private val _raw = "raw-value"
  private val _confidential = Confidential(_raw, DataConfidentiality.Personal)

  "Confidential" should {
    "mask every presentation except print" in {
      Given("a value held with its confidentiality")
      When("each presentation is requested")
      val masked = Vector(
        _confidential.display, _confidential.show, _confidential.log, _confidential.toString,
        _confidential.pretty, _confidential.tooltip, _confidential.embed(4),
        _confidential.fingerprint, s"${_confidential}",
        summon[Present[Confidential[String]]].fingerprint(_confidential)
      )

      Then("only print and expose give the raw value")
      all(masked) shouldBe Confidential.MASK
      _confidential.print shouldBe _raw
      _confidential.expose shouldBe _raw
    }

    "keep the value and its confidentiality as its identity" in {
      Given("equal and different confidential values")
      Then("equality follows both parts")
      Confidential(1, DataConfidentiality.Personal) shouldBe Confidential(1, DataConfidentiality.Personal)
      Confidential(1, DataConfidentiality.Personal) should not be Confidential(1, DataConfidentiality.Secret)
      Confidential(1).map(_ + 1) shouldBe Confidential(2)
    }

    "wrap a value only when its confidentiality requires masking" in {
      Given("one value in each confidentiality")
      Then("public and internal values stay plain")
      Confidential.protect(_raw, DataConfidentiality.Public) shouldBe _raw
      Confidential.protect(_raw, DataConfidentiality.Internal) shouldBe _raw
      Confidential.protect(_raw, DataConfidentiality.Personal) shouldBe _confidential
      Confidential.protect(_confidential, DataConfidentiality.Public) shouldBe _confidential
    }
  }

  "Collections and Records of confidential values" should {
    "mask the elements in display and show" in {
      Given("each supported container")
      val containers = Vector[Any](
        Vector(_confidential), Vector.fill(5)(_confidential), Set(_confidential),
        Map("key" -> _confidential), NonEmptyVector.one(_confidential), Some(_confidential),
        Record.data("key" -> _confidential), Record.data("nested" -> Record.data("key" -> _confidential))
      )

      Then("no element is shown raw")
      containers.foreach { container =>
        Presentable.display(container) should not include _raw
        Presentable.show(container) should not include _raw
        Presentable.display(container) should include(Confidential.MASK)
      }
    }

    "write the mask to structured output without failure" in {
      Given("a Record that holds a confidential number alone, in a sequence and in a Record")
      val number = Confidential(BigDecimal(987654))
      val record = Record.data("a" -> number, "b" -> Vector(number), "c" -> Record.data("d" -> number))

      Then("JSON, YAML and XML succeed with the mask")
      RecordEncoder.jsonC(record) shouldBe Consequence.success(
        """{"a":"[redacted]","b":["[redacted]"],"c":{"d":"[redacted]"}}"""
      )
      Vector(RecordEncoder.yamlC(record), RecordEncoder.xmlC(record)).foreach { result =>
        result.isSuccess shouldBe true
        result.TAKE should not include "987654"
      }
      number.asJson.noSpaces shouldBe "\"[redacted]\""
    }

    "return a value that holds nothing confidential unchanged" in {
      Given("a plain collection")
      val plain = List(1, 2)
      Then("mask returns the same instance")
      Confidential.mask(plain).asInstanceOf[AnyRef] should be theSameInstanceAs plain
    }
  }

  "External value conversion" should {
    "refuse a confidential value instead of storing its mask" in {
      Given("a conversion that may feed persistence")
      When("a confidential value reaches it without an adapter")
      val result = ExternalValueEncoder.encodeC(_confidential)
      Then("it fails, and an adapter can expose the value explicitly")
      result.isSuccess shouldBe false
      result.show should not include _raw
      ExternalValueEncoder.encodeC(_confidential, { case m: Confidential[?] =>
        Consequence.success(m.expose)
      }) shouldBe Consequence.success(_raw)
    }
  }

  "Password" should {
    "be masked like a confidential value" in {
      Given("a password")
      val password = Password(_raw)
      Then("its presentation is masked and its value is available explicitly")
      Vector(password.display, password.show, password.toString, password.log, password.fingerprint)
        .foreach(_ shouldBe Confidential.MASK)
      password.value shouldBe _raw
    }
  }
}
