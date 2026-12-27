package org.goldenport.protocol.handler.ingress

import java.net.URI
import java.net.URL
import java.net.http.HttpClient
import java.net.http.HttpResponse.BodyHandlers
import java.nio.file.Files
import java.nio.file.Paths
import scala.util.control.NonFatal

import org.goldenport.Consequence
import org.goldenport.bag.Bag
import org.goldenport.datatype.{ContentType, MimeBody, MimeType}
import org.goldenport.observation.{Cause, Descriptor}
import org.goldenport.protocol.{Argument, Property, Switch}
import org.goldenport.protocol.Request
import org.goldenport.protocol.spec.OperationDefinition
import org.goldenport.protocol.spec.ParameterDefinition
import org.goldenport.protocol.spec.ServiceDefinitionGroup
import org.goldenport.http.HttpRequest
import org.goldenport.schema.Multiplicity
import org.goldenport.schema.DeviationKind

/*
 * @since   Dec. 28, 2025
 *  version Jan.  2, 2026
 *  version Jan. 28, 2026
 *  version Apr. 11, 2026
 *  version Apr. 27, 2026
 *  version Jul. 20, 2026
 *  version Aug. 10, 2026
 * @version Oct. 28, 2026
 * @author  ASAMI, Tomoharu
 */
abstract class Ingress[T] {
  def inputClass: Class[T] = classOf[Any].asInstanceOf[Class[T]]
  def encode(op: OperationDefinition, in: T): Consequence[Request]
}

object Ingress {
  def recordToArguments(record: org.goldenport.record.Record): List[Argument] =
    record.fields.map { field =>
      Argument(field.key, field.value.single, None)
    }.toList

  def recordToParameters(
    op: OperationDefinition,
    record: org.goldenport.record.Record
  ): (List[Argument], List[Switch], List[Property]) = {
    val definitions = op.specification.request.parameters
    val switchnames = _name_map(definitions, ParameterDefinition.Kind.Switch)
    val propertynames = _name_map(definitions, ParameterDefinition.Kind.Property)
    val argumentnames = _name_map(definitions, ParameterDefinition.Kind.Argument)
    record.fields.foldLeft((List.empty[Argument], List.empty[Switch], List.empty[Property])) {
      case (z, field) =>
        val value = field.value.single
        val definition =
          if (switchnames.contains(field.key)) None
          else argumentnames.get(field.key).flatMap { name =>
            definitions.find(p => p.kind == ParameterDefinition.Kind.Argument && p.name == name)
          }.orElse(propertynames.get(field.key).flatMap { name =>
            definitions.find(p => p.kind == ParameterDefinition.Kind.Property && p.name == name)
          })
        val collection = definition.exists(p => _allows_multiple(p.multiplicity))
        val values = value match {
          case carrier: Vector[?] if collection => Vector(carrier)
          case _ => _field_values(value)
        }
        if (values.isEmpty) {
          val (arguments, switches, properties) = z
          val key = field.key
          argumentnames.get(key) match {
            case Some(name) =>
              (arguments :+ Argument(name, Vector.empty, None), switches, properties)
            case None =>
              propertynames.get(key) match {
                case Some(name) =>
                  (arguments, switches, properties :+ Property(name, Vector.empty, None))
                case None =>
                  z
              }
          }
        } else values.foldLeft(z) {
          case ((arguments, switches, properties), value) =>
            val key = field.key
            switchnames.get(key) match {
              case Some(name) =>
                (arguments, switches :+ Switch(name, _boolean_value(value), None), properties)
              case None =>
                argumentnames.get(key) match {
                  case Some(name) =>
                    (arguments :+ Argument(name, value, None), switches, properties)
                  case None =>
                    propertynames.get(key) match {
                      case Some(name) =>
                        (arguments, switches, properties :+ Property(name, value, None))
                      case None =>
                        (arguments :+ Argument(key, value, None), switches, properties)
                    }
                }
            }
        }
    }
  }

  private def _allows_multiple(multiplicity: Multiplicity): Boolean =
    multiplicity match {
      case Multiplicity.One | Multiplicity.ZeroOne => false
      case Multiplicity.OneMore | Multiplicity.ZeroMore => true
      case Multiplicity.Range(_, to) => to > 1
      case Multiplicity.Ranges(ranges) => ranges.exists(_.head.to > 1)
    }

  private def _field_values(value: Any): Vector[Any] =
    value match {
      case xs: Vector[?] => xs.asInstanceOf[Vector[Any]]
      case xs: Seq[?] if !value.isInstanceOf[String] => xs.toVector.asInstanceOf[Vector[Any]]
      case xs: Array[?] if !value.isInstanceOf[Array[Byte]] => xs.toVector.asInstanceOf[Vector[Any]]
      case _ => Vector(value)
    }

  def recordToStringArguments(record: org.goldenport.record.Record): List[Argument] =
    record.asNameStringVector.map {
      case (k, v) => Argument(k, v, None)
    }.toList

  // positional args -> named Arguments (param1, param2, ...)
  def positionalToArguments(values: Seq[String]): List[Argument] =
    values.zipWithIndex.map {
      case (v, i) => Argument(s"param${i + 1}", v, None)
    }.toList

  private def _boolean_value(value: Any): Boolean =
    value match {
      case b: Boolean => b
      case s: String =>
        s.trim.toLowerCase(java.util.Locale.ROOT) match {
          case "true" | "yes" | "on" | "1" => true
          case _ => false
        }
      case n: java.lang.Number => n.intValue != 0
      case _ => false
    }

  private def _name_map(
    definitions: List[ParameterDefinition],
    kind: ParameterDefinition.Kind
  ): Map[String, String] =
    definitions.collect {
      case p if p.kind == kind => p.names.map(_ -> p.name)
    }.flatten.toMap
}

final case class IngressCollection(
  ingresses: Vector[Ingress[?]] = Vector.empty
) {
  def ++(that: IngressCollection): IngressCollection =
    IngressCollection(this.ingresses ++ that.ingresses)

  def findByInput[I](clazz: Class[I]): Option[Ingress[I]] =
    ingresses.collectFirst {
      case ingress if ingress.inputClass == clazz =>
        ingress.asInstanceOf[Ingress[I]]
    }

  def ingress(args: Array[String]): Consequence[ArgsIngress] = {
    val _ = args
    ingresses.collectFirst { case ingress: ArgsIngress => ingress } match {
      case Some(ingress) => Consequence.success(ingress)
      case None => Consequence.argumentMissingInput(args.toIndexedSeq)
    }
  }

  def ingress(req: HttpRequest): Consequence[RestIngress] = {
    val _ = req
    ingresses.collectFirst { case ingress: RestIngress => ingress } match {
      case Some(ingress) => Consequence.success(ingress)
      case None => Consequence.argumentMissingInput(req)
    }
  }
}

object IngressCollection {

  /** Canonical empty instance */
  val empty: IngressCollection =
    new IngressCollection(Vector.empty)

  val default: IngressCollection =
    new IngressCollection(Vector(ArgsIngress(), RestIngress()))

  /** Binary-compatible zero-arg constructor */
  def apply(): IngressCollection =
    empty

  def apply(p: Ingress[?], ps: Ingress[?]*): IngressCollection =
    IngressCollection((p +: ps).toVector)
}

abstract class ArgsIngress(
  protected val resolver: ArgsIngress.ExternalRefResolver = ArgsIngress.defaultExternalRefResolver
) extends Ingress[Array[String]] {
  override def inputClass: Class[Array[String]] = classOf[Array[String]]

  def encode(
    services: ServiceDefinitionGroup,
    args: Array[String]
  ): Consequence[Request] = {
    val (service, operation, opdef, rest) =
      _resolve_service_operation(services, args)

    val requestconsequence =
      opdef match {
        case Some(definition) =>
          parse_args(definition, Array(operation) ++ rest)
        case None =>
          parse_args(Array(operation) ++ rest)
      }

    requestconsequence.map { parsed =>
      Request(
        component = None,
        service = service,
        operation = parsed.operation,
        arguments = parsed.arguments,
        switches = parsed.switches,
        properties = parsed.properties
      )
    }
  }

  override def encode(
    op: OperationDefinition,
    args: Array[String]
  ): Consequence[Request] = {
    parse_args(op, args).map { parsed =>
      Request(
        component = None,
        service = None,
        operation = parsed.operation,
        arguments = parsed.arguments,
        switches = parsed.switches,
        properties = parsed.properties
      )
    }
  }

  def encode(args: Array[String]): Consequence[Request] =
    Consequence.protocolInvalid(
      Descriptor.Facet.Name("ArgsIngress.encode"),
      Descriptor.Facet.Reason("service-definitions-required")
    )

  protected final case class ParsedArgs(
    operation: String,
    arguments: List[Argument],
    switches: List[Switch],
    properties: List[Property]
  )

  protected def parse_args(args: Array[String]): Consequence[ParsedArgs] = {
    val operation = args.headOption.getOrElse("")
    val rest = args.drop(1)
    parse_params(rest).map { case (arguments, switches, properties) =>
      ParsedArgs(operation, arguments, switches, properties)
    }
  }

  protected def parse_args(
    op: OperationDefinition,
    args: Array[String]
  ): Consequence[ParsedArgs] = {
    val operation = args.headOption.getOrElse("")
    val rest = args.drop(1)
    parse_params(op, rest).map { case (arguments, switches, properties) =>
      ParsedArgs(operation, arguments, switches, properties)
    }
  }

  protected def parse_params(
    params: Array[String]
  ): Consequence[(List[Argument], List[Switch], List[Property])] = {
    _parse_params(params, Map.empty, Map.empty, Map.empty)
  }

  protected def parse_params(
    op: OperationDefinition,
    params: Array[String]
  ): Consequence[(List[Argument], List[Switch], List[Property])] = {
    val definitions = op.specification.request.parameters
    val switchnames = _name_map(definitions, ParameterDefinition.Kind.Switch)
    val propertynames = _name_map(definitions, ParameterDefinition.Kind.Property)
    val argumentnames = _name_map(definitions, ParameterDefinition.Kind.Argument)
    _parse_params(params, switchnames, propertynames, argumentnames)
  }

  private def _parse_params(
    params: Array[String],
    switchnames: Map[String, String],
    propertynames: Map[String, String],
    argumentnames: Map[String, String]
  ): Consequence[(List[Argument], List[Switch], List[Property])] = {
    var arguments: List[Argument] = Nil
    var switches: List[Switch] = Nil
    var properties: List[Property] = Nil
    var posindex = 0
    var consumedarguments: Set[String] = Set.empty

    var i = 0
    while (i < params.length) {
      val s = params(i)
      if (s.startsWith("--") && s.contains("=")) {
        val parts = s.drop(2).split("=", 2)
        val key = if (parts.nonEmpty) parts(0) else ""
        val value = if (parts.length > 1) parts(1) else ""
        switchnames.get(key) match {
          case Some(name) =>
            switches = switches :+ Switch(name, true, None)
          case None =>
            val name = propertynames.getOrElse(key, key)
            _resolve_value(value) match {
              case Consequence.Success(v) =>
                properties = properties :+ Property(name, v, None)
              case f: Consequence.Failure[_] =>
                return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
            }
        }
      } else if (s.startsWith("--")) {
        val key = s.drop(2)
        switchnames.get(key) match {
          case Some(name) =>
            switches = switches :+ Switch(name, true, None)
          case None if i + 1 < params.length && !params(i + 1).startsWith("-") =>
            val value = params(i + 1)
            argumentnames.get(key) match {
              case Some(name) =>
                _resolve_value(value) match {
                  case Consequence.Success(v) =>
                    arguments = arguments :+ Argument(name, v, None)
                    consumedarguments = consumedarguments + name
                  case f: Consequence.Failure[_] =>
                    return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
                }
              case None =>
                val name = propertynames.getOrElse(key, key)
                _resolve_value(value) match {
                  case Consequence.Success(v) =>
                    properties = properties :+ Property(name, v, None)
                  case f: Consequence.Failure[_] =>
                    return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
                }
            }
            i += 1
          case None =>
            propertynames.get(key) match {
              case Some(name) =>
                properties = properties :+ Property(name, "", None)
              case None =>
                switches = switches :+ Switch(key, true, None)
            }
        }
      } else if (s.startsWith("-") && s.length > 1) {
        val keyvalue = s.drop(1)
        if (keyvalue.contains("=")) {
          val parts = keyvalue.split("=", 2)
          val key = if (parts.nonEmpty) parts(0) else ""
          val value = if (parts.length > 1) parts(1) else ""
          switchnames.get(key) match {
            case Some(name) =>
              switches = switches :+ Switch(name, true, None)
            case None =>
              val name = propertynames.getOrElse(key, key)
              _resolve_value(value) match {
                case Consequence.Success(v) =>
                  properties = properties :+ Property(name, v, None)
                case f: Consequence.Failure[_] =>
                  return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
              }
          }
        } else {
          val key = keyvalue
          switchnames.get(key) match {
            case Some(name) =>
              switches = switches :+ Switch(name, true, None)
            case None if i + 1 < params.length && !params(i + 1).startsWith("-") =>
              val value = params(i + 1)
              argumentnames.get(key) match {
                case Some(name) =>
                  _resolve_value(value) match {
                    case Consequence.Success(v) =>
                      arguments = arguments :+ Argument(name, v, None)
                    consumedarguments = consumedarguments + name
                    case f: Consequence.Failure[_] =>
                      return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
                  }
                case None =>
                  val name = propertynames.getOrElse(key, key)
                  _resolve_value(value) match {
                    case Consequence.Success(v) =>
                      properties = properties :+ Property(name, v, None)
                    case f: Consequence.Failure[_] =>
                      return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
                  }
            }
              i += 1
            case None =>
              propertynames.get(key) match {
                case Some(name) =>
                  properties = properties :+ Property(name, "", None)
                case None =>
                  switches = switches :+ Switch(key, true, None)
              }
          }
        }
      } else {
        // positional argument
        val remaining =
          argumentnames.values.toSet.diff(consumedarguments).toList.sorted
        remaining match {
          case name :: _ =>
            _resolve_value(s) match {
              case Consequence.Success(v) =>
                arguments = arguments :+ Argument(name, v, None)
                consumedarguments = consumedarguments + name
              case f: Consequence.Failure[_] =>
                return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
            }
          case Nil =>
            _resolve_value(s) match {
              case Consequence.Success(v) =>
                posindex += 1
                arguments = arguments :+ Argument(s"param$posindex", v, None)
              case f: Consequence.Failure[_] =>
                return f.asInstanceOf[Consequence[(List[Argument], List[Switch], List[Property])]]
            }
        }
      }
      i += 1
    }

    Consequence.success((arguments, switches, properties))
  }

  private def _resolve_value(value: String): Consequence[Any] = {
    if (value.startsWith("@")) {
      val ref = value.drop(1)
      ArgsIngress
        .parseExternalRef(ref)
        .flatMap { uri =>
          resolver.resolve(uri).map { resolved =>
            val inferred =
              resolved.contentType.orElse {
                val path = Option(uri.getPath).getOrElse("")
                val suffix =
                  path.lastIndexOf('.') match {
                    case -1 => ""
                    case i  => path.substring(i + 1)
                  }
                MimeType.fromSuffix(suffix).map { mt =>
                  ContentType(mt, None, Map.empty[String, String])
                }
              }
            val contenttype = inferred.getOrElse(ContentType.APPLICATION_OCTET_STREAM)
            MimeBody(contenttype, resolved.bag)
          }
        }
    } else Consequence.success(value)
  }

  private def _name_map(
    definitions: List[ParameterDefinition],
    kind: ParameterDefinition.Kind
  ): Map[String, String] =
    definitions.collect {
      case p if p.kind == kind => p.names.map(_ -> p.name)
    }.flatten.toMap

  private def _resolve_service_operation(
    services: ServiceDefinitionGroup,
    args: Array[String]
  ): (Option[String], String, Option[OperationDefinition], Array[String]) = {
    if (args.isEmpty)
      return (None, "", None, Array.empty[String])

    val head = args(0)
    services.services.find(_.name == head) match {
      case Some(service) =>
        val operation = args.lift(1).getOrElse("")
        val opdef = service.operations.operations.find(_.name == operation)
        val rest = if (args.length > 2) args.drop(2) else Array.empty[String]
        (Some(service.name), operation, opdef, rest)
      case None =>
        val operation = head
        val opdef =
          services.services
            .iterator
            .flatMap(_.operations.operations.toVector)
            .find(_.name == operation)
        (None, operation, opdef, args.drop(1))
    }
  }
}
object ArgsIngress {
  case class Instance() extends ArgsIngress() {
  }

  def apply(): ArgsIngress = new Instance()

  final case class ResolvedExternalRef(
    contentType: Option[ContentType],
    bag: Bag
  )

  trait ExternalRefResolver {
    def resolve(uri: URI): Consequence[ResolvedExternalRef]
  }

  private val _http_client: HttpClient = HttpClient.newHttpClient()

  def defaultExternalRefResolver: ExternalRefResolver =
    externalRefResolver(_read_http)

  private[ingress] def externalRefResolver(
    httpAction: URI => ResolvedExternalRef
  ): ExternalRefResolver =
    new ExternalRefResolver {
      override def resolve(uri: URI): Consequence[ResolvedExternalRef] = {
        val scheme = Option(uri.getScheme).getOrElse("").toLowerCase
        scheme match {
          case "" | "file" =>
            Consequence {
              val path = Paths.get(uri)
              val bytes = Files.readAllBytes(path)
              ResolvedExternalRef(None, Bag.fromBytes(bytes))
            }
          case "http" | "https" =>
            _resolve_http(uri, httpAction)
          case other =>
            Consequence.resourceUnsupported(
              Descriptor.Facet.Name("@ref.scheme"),
              Descriptor.Facet.Deviation(DeviationKind.NotAllowed),
              Descriptor.Facet.Actual(other)
            )
        }
      }
    }

  private def _read_http(uri: URI): ResolvedExternalRef = {
    val request = java.net.http.HttpRequest.newBuilder(uri).GET().build()
    val response = _http_client.send(request, BodyHandlers.ofByteArray())
    val header = response.headers().firstValue("content-type")
    val contenttype =
      if (header.isPresent)
        Some(ContentType.parse(header.get()))
      else None
    ResolvedExternalRef(contenttype, Bag.fromBytes(response.body()))
  }

  private def _resolve_http(
    uri: URI,
    httpaction: URI => ResolvedExternalRef
  ): Consequence[ResolvedExternalRef] =
    try {
      Consequence.success(httpaction(uri))
    } catch {
      case e: InterruptedException =>
        Thread.currentThread().interrupt()
        throw e
      case NonFatal(e) =>
        Cause.interruption(e) match {
          case Some(interrupted) =>
            Thread.currentThread().interrupt()
            throw interrupted
          case None =>
            Cause.availabilityKind(e) match {
              case Some(_) =>
                Consequence.networkUnavailable(
                  _availability_message(e, uri),
                  uri.toString,
                  e,
                  Seq(Descriptor.Facet.Component("external-ref-resolver"))
                )
              case None =>
                Consequence {
                  throw e
                }
            }
        }
    }

  private def _availability_message(e: Throwable, uri: URI): String =
    Option(e.getMessage).filter(_.nonEmpty).getOrElse(
      s"External reference is unavailable: ${uri}"
    )

  def parseExternalRef(ref: String): Consequence[URI] = {
    try {
      val uri = new URI(ref)
      val scheme = Option(uri.getScheme).getOrElse("").toLowerCase
      if (scheme == "http" || scheme == "https" || scheme == "file") {
        Consequence.success(uri)
      } else if (scheme == "") {
        Consequence.success(Paths.get(ref).toUri)
      } else {
        Consequence.resourceUnsupported(
          Descriptor.Facet.Name("@ref.scheme"),
          Descriptor.Facet.Deviation(DeviationKind.NotAllowed),
          Descriptor.Facet.Actual(scheme)
        )
      }
    } catch {
      case NonFatal(e) =>
        Consequence.resourceInvalid(
          Descriptor.Facet.Name("@ref"),
          Descriptor.Facet.Deviation(DeviationKind.FormatMismatch)
        )
    }
  }
}

// compatibility
case class DefaultArgsIngress() extends ArgsIngress()

abstract class UrlIngress extends Ingress[URL] {
  override def inputClass: Class[URL] = classOf[URL]

  override def encode(op: OperationDefinition, url: URL): Consequence[Request] = {
    val _ = op
    encode(url)
  }

  def encode(url: URL): Consequence[Request]
}

abstract class RestIngress extends Ingress[HttpRequest] {
  override def inputClass: Class[HttpRequest] = classOf[HttpRequest]

  override def encode(
    op: OperationDefinition,
    req: HttpRequest
  ): Consequence[Request] = {
    val isget = req.method == HttpRequest.GET
    val queryempty = req.query.fields.isEmpty
    val formempty = req.form.fields.isEmpty
    val bodyempty = req.body.forall(_.metadata.size.contains(0L))
    if (isget && queryempty && formempty && bodyempty) {
      Consequence.success(
        Request(
          component = None,
          service = None,
          operation = op.name,
          arguments = Nil,
          switches = Nil,
          properties = Nil
        )
      )
    } else {
      val inputs =
        req.method match {
          case HttpRequest.GET     => req.query
          case HttpRequest.POST    => req.form
          case HttpRequest.PUT     => req.form
          case HttpRequest.DELETE  => req.query
        }

      val (arguments, switches, properties0) =
        Ingress.recordToParameters(op, inputs)
      val properties =
        properties0 ++ req.header.asNameStringVector.map {
          case (k, v) => Property(k, v, None)
        }.toList

      Consequence.success(
        Request(
          component = None,
          service = None,
          operation = op.name,
          arguments = arguments,
          switches = switches,
          properties = properties
        )
      )
    }
  }
}

object RestIngress {
  case class Instance() extends RestIngress {
  }

  def apply(): RestIngress = Instance()
}
