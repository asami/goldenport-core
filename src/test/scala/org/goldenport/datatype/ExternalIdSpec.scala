package org.goldenport.datatype

import java.time.Instant
import io.circe.Json
import org.goldenport.Consequence
import org.goldenport.id.UniversalId
import org.goldenport.observation.Descriptor
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

final class ExternalIdSpec extends AnyWordSpec with Matchers {
  "ExternalId" should {
    "preserve externally assigned punctuation through the string codec" in {
      val codec = summon[io.circe.Codec[ExternalId]]
      val text = "provider.v2:job-30"
      val identifier = ExternalId.create(text).toOption.get

      identifier.value shouldBe text
      codec(identifier) shouldBe Json.fromString(text)
      codec.decodeJson(Json.fromString(text)).map(_.value) shouldBe Right(text)
      StringDataType.isValidIdentifier(text) shouldBe false
    }

    "reject absent values, surrounding whitespace and control characters" in {
      val codec = summon[io.circe.Codec[ExternalId]]
      Vector("", " job", "job ", "job\n10").foreach { text =>
        ExternalId.create(text).isSuccess shouldBe false
        codec.decodeJson(Json.fromString(text)).isLeft shouldBe true
      }
      codec.decodeJson(Json.Null).isLeft shouldBe true
    }

    "bound both ASCII and multibyte identifiers by their UTF-8 size" in {
      val codec = summon[io.circe.Codec[ExternalId]]
      val max = ExternalId.MAX_UTF8_BYTES
      val cases = Vector("a" * max, "あ" * (max / 3) + "a" * (max % 3))
      cases.foreach { text =>
        ExternalId.create(text).toOption.map(_.value) shouldBe Some(text)
        ExternalId.create(text + "a").isSuccess shouldBe false
        codec.decodeJson(Json.fromString(text + "a")).isLeft shouldBe true
        intercept[IllegalArgumentException] {
          new ExternalId(text + "a") {}
        }
      }
    }

    "share a base for observation while keeping each identifier family distinct" in {
      val internal = Identifier("entity_30")
      val universal = new UniversalId("svc", "ops", "job", None, Some(Instant.EPOCH), Some("fixed")) {}
      val external = ExternalId.create("provider.v2:job-30").toOption.get
      val managed = new SpecialId("ordered-review:30", 64) {}
      val ids = Vector[IdentifierBase](internal, universal, external, managed)

      ids.map(_.value) shouldBe Vector("entity_30", "svc-ops-job-0-fixed", "provider.v2:job-30", "ordered-review:30")
      ids.foreach { id =>
        Descriptor.Facet.Id(id).id shouldBe id.value
        val missing = Consequence.successOrEntityNotFound(Option.empty[Int])(id)
        missing shouldBe a[Consequence.Failure[?]]
      }
      assertDoesNotCompile("val id: Identifier = ExternalId.create(\"provider:job\").toOption.get")
      assertDoesNotCompile("def narrow(id: SpecialId): Identifier = id")
      assertDoesNotCompile("def narrow(id: org.goldenport.id.UniversalId): Identifier = id")
    }
  }
}
