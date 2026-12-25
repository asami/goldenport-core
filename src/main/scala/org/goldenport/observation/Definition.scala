package org.goldenport.observation

import org.goldenport.id.UniversalId
import org.goldenport.record.Record
import org.goldenport.text.Presentable
import org.goldenport.util.SmEnum

/**
 * Identifies a definition that decided a result, such as a rule or a function.
 *
 * The id identifies the definition itself. The path is its logical location, a
 * second way to find it. It is a sequence of names, written as `/a/b/c`. The
 * owner of the definition assigns the id, the path and the version, and gives
 * the segments of the path their meaning.
 */
/*
 * @since   Dec. 25, 2026
 * @version Dec. 25, 2026
 * @author  ASAMI, Tomoharu
 */
final case class Definition(
  kind: Definition.Kind,
  id: Option[UniversalId] = None,
  path: Vector[String] = Vector.empty,
  version: Option[String] = None
) extends Presentable {
  require(id.nonEmpty || path.nonEmpty, "A definition needs an id or a path")
  require(path.forall(x => x.nonEmpty && !x.contains('/')), "Invalid segment in the path of a definition")

  /** The path in its text form, such as `/a/b/c`. */
  def getPathText: Option[String] =
    Option.when(path.nonEmpty)(path.mkString("/", "/", ""))

  def print: String =
    s"${kind.value}:" +
      Vector(id.map(_.value), getPathText).flatten.mkString(":") +
      version.fold("")(x => s"@${x}")

  def toRecord: Record = Record.dataOption(
    "kind" -> Some(kind.value),
    "id" -> id.map(_.value),
    "path" -> getPathText,
    "version" -> version
  )
}

object Definition {
  enum Kind extends SmEnum { case Rule, Function }

  def rule(
    id: UniversalId,
    path: Vector[String],
    version: Option[String] = None
  ): Definition =
    Definition(Kind.Rule, Some(id), path, version)

  def function(
    path: Vector[String],
    version: Option[String] = None
  ): Definition =
    Definition(Kind.Function, None, path, version)
}
