package org.goldenport.datatype

import java.nio.charset.StandardCharsets.UTF_8

/** Common string representation of identifiers with distinct validation rules.
  * Each identifier family defines its own syntax and URL handling.
  *
  * @since Nov. 30, 2026
  */
abstract class IdentifierBase() extends StringDataType() {
  override protected def length_min: Int = 1
  override protected def length_max: Int = Int.MaxValue
  override protected def is_valid(value: String): Boolean = value.nonEmpty
}

object IdentifierBase {
  /** Check a family-specific byte limit before any UTF-8 conversion. */
  def isBoundedValue(value: String, maxUtf8Bytes: Int): Boolean =
    Option(value).exists(text => text.nonEmpty && text.length <= maxUtf8Bytes &&
      text == text.trim && !text.exists(_.isControl) && text.getBytes(UTF_8).length <= maxUtf8Bytes)
}
