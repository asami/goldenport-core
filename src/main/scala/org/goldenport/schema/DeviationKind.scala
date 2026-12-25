package org.goldenport.schema

import org.goldenport.util.SmEnum

/**
 * How a value deviates from what is required.
 *
 * Taxonomy tells where a problem is and what is wrong in general. A DeviationKind
 * tells in which way the value misses the requirement, so that a program can
 * decide without reading a message.
 */
/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
enum DeviationKind extends SmEnum {
  /** Below the lower bound of the range. */
  case BelowMinimum
  /** Above the upper bound of the range. */
  case AboveMaximum
  /** Shorter than the permitted length. */
  case TooShort
  /** Longer than the permitted length. */
  case TooLong
  /** Fewer elements than permitted. */
  case TooFew
  /** More elements than permitted. */
  case TooMany
  /** Not present, or null. */
  case Absent
  /** Present, but without content. */
  case Empty
  /** Not a member of the permitted values. */
  case NotAllowed
  /** Not of the required type. */
  case TypeMismatch
  /** Not in the required format. */
  case FormatMismatch
  /** Different from the value that it must be equal to. */
  case Mismatch
  /** Given more than once where it must be unique. */
  case Duplicate
}
