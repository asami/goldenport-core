val scala3Version = "3.9.0"

// Qualify only the collection API and its usage specification under the
// selected compiler policy; legacy Core sources retain their existing options.
lazy val CollectionStrict = config("collectionStrict").extend(Test)

lazy val root = project
  .in(file("."))
  .configs(CollectionStrict)
  .settings(inConfig(CollectionStrict)(Defaults.testSettings))
  .settings(
    organization := "org.goldenport",
    name := "goldenport-core",
    version := "1.0.0",

    scalaVersion := scala3Version,
    Compile / scalacOptions ++= Seq("-release:17", "-deprecation"),
    Compile / javacOptions ++= Seq("--release", "17"),
    CollectionStrict / sources := Seq(
      baseDirectory.value / "src/main/scala/org/goldenport/util/TypeSafeCollections.scala",
      baseDirectory.value / "src/test/scala/org/goldenport/util/TypeSafeCollectionsSpec.scala"
    ),
    CollectionStrict / dependencyClasspath := (Test / dependencyClasspath).value,
    CollectionStrict / scalacOptions := Seq(
      "-release:17", "-language:strictEquality", "-Yexplicit-nulls", "-Wsafe-init",
      "-Wvalue-discard", "-Wnonunit-statement", "-Wunused:imports,privates,locals",
      "-unchecked", "-deprecation", "-feature", "-Werror"
    ),
    Test / compile := ((Test / compile) dependsOn (CollectionStrict / compile)).value,

    libraryDependencies += "com.novocode" % "junit-interface" % "0.11" % "test",
    libraryDependencies += "org.typelevel" %% "cats-core" % "2.13.0",
    libraryDependencies += "org.typelevel" %% "cats-kernel-laws" % "2.13.0",
    libraryDependencies += "org.typelevel" %% "cats-free" % "2.13.0",
    libraryDependencies += "org.typelevel" %% "cats-effect" % "3.7.2",
    libraryDependencies += "org.typelevel" %% "kittens" % "3.5.0",
    libraryDependencies += "org.scalatest" %% "scalatest" % "3.2.20",
    libraryDependencies += "org.typelevel" %% "cats-testkit" % "2.13.0" % "test",
    libraryDependencies += "org.typelevel" %% "discipline-core" % "1.7.0" % "test",
    libraryDependencies += "org.typelevel" %% "discipline-scalatest" % "2.3.0" % "test",
    libraryDependencies += "org.typelevel" %% "spire" % "0.18.0",
    libraryDependencies += "io.circe" %% "circe-core" % "0.14.17",
    libraryDependencies += "io.circe" %% "circe-generic" % "0.14.17",
    libraryDependencies += "io.circe" %% "circe-parser" % "0.14.17",
    libraryDependencies += "com.typesafe" % "config" % "1.4.10",
    libraryDependencies += "org.yaml" % "snakeyaml" % "2.7",
    libraryDependencies += "com.fasterxml.jackson.dataformat" % "jackson-dataformat-toml" % "2.23.1",
    libraryDependencies += "org.apache.poi" % "poi-ooxml" % "6.0.1",
    // Test-only bridge for POI's Log4j API; consumers retain ownership of the logging backend.
    libraryDependencies += "org.apache.logging.log4j" % "log4j-to-jul" % "2.26.1" % Test,
    // Phase 127 release baseline for dependencies otherwise selected transitively.
    libraryDependencies ++= Seq(
      "org.apache.commons" % "commons-lang3" % "3.22.0",
      "org.scala-lang.modules" %% "scala-xml" % "2.5.0",
      "org.scalacheck" %% "scalacheck" % "1.20.0",
      "org.typelevel" %% "algebra" % "2.13.0",
      "org.typelevel" %% "cats-mtl" % "1.7.0",
      "org.typelevel" %% "shapeless3-deriving" % "3.6.0",
      "junit" % "junit" % "4.13.2" % Test,
      "org.hamcrest" % "hamcrest-core" % "3.0" % Test,
      "org.scalatestplus" %% "scalacheck-1-18" % "3.2.19.0" % Test
    ),
    publishMavenStyle := true,
    Compile / packageDoc / publishArtifact := false,

    publishTo := {
      val repo = sys.env.get("SIMPLEMODELING_MAVEN_LOCAL")
        .map(file)
        .getOrElse(baseDirectory.value / "maven-local")

      Some(
        Resolver.file(
          "local-simplemodeling-maven",
          repo
        )
      )
    }
  )
