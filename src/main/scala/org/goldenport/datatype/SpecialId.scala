package org.goldenport.datatype

/** Base for an application-owned identifier family with its own representation.
  * A subtype may impose additional syntax after the common byte-limit check.
  *
  * @since Nov. 30, 2026
  */
abstract class SpecialId(final val value: String, maxUtf8Bytes: Int) extends IdentifierBase() {
  override protected final def do_validation_in_init: Boolean = false
  override protected final def length_max: Int = maxUtf8Bytes
  override protected final def is_valid(value: String): Boolean =
    IdentifierBase.isBoundedValue(value, maxUtf8Bytes)

  require(is_valid(value), "Invalid application identifier")
}
