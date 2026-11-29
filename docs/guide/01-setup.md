[Forge documentation](../README.md) › [User guide](README.md) › Setting up a project

# 1. Setting up a project

A language built with Forge is a program in two parts. The `.forge` file describes the language, and Forge
compiles it into code, here Kotlin. A small program of your own, the *driver*, uses that code: it reads a file,
hands it to the generated parser and prints what comes out. In this chapter we set up a Gradle project that
regenerates the code whenever the `.forge` file changes and compiles it together with the driver.

If you use IntelliJ IDEA with the [Forge plugin](../tools/intellij.md), File | New | Project... | Forge creates
exactly this kind of project. Name it `pocket`, choose "Empty", the target Kotlin and the package `pocket`, replace
the contents of the two files it creates with those in [The two source files](#the-two-source-files), and go on to
[Running it](#running-it). Doing it by hand takes a few minutes and shows that nothing magic is going on.

## The compiler as a jar

The build needs the Forge compiler as a library. In your clone of the Forge repository, build it with

```
./gradlew :jar
```

which writes `build/libs/Forge-1.0-SNAPSHOT.jar`. Create a directory for the project, `pocket`, and copy the jar into
it as `lib/forge-compiler.jar`. The project needs a Gradle wrapper too. If you have Gradle installed, run
`gradle wrapper` in the new directory; otherwise copy `gradlew`, `gradlew.bat` and the `gradle` directory from the
Forge repository.

## The build

`settings.gradle.kts` only names the project:

```kotlin
rootProject.name = "pocket"
```

`build.gradle.kts` does the real work. It declares a task, `generateForge`, that runs the Forge compiler on
`src/main/forge/pocket.forge` and writes the result to `build/generated/forge`, and it tells the Kotlin compiler to
include that directory and to run the task first:

```kotlin
plugins {
    kotlin("jvm") version "2.3.10"
    application
}

repositories {
    mavenCentral()
}

// the Forge compiler and what it needs to run
val forgeCompiler by configurations.creating
dependencies {
    forgeCompiler(files("lib/forge-compiler.jar"))
    forgeCompiler("org.antlr:antlr4-runtime:4.13.1")
    forgeCompiler("org.jetbrains.kotlin:kotlin-stdlib:2.3.10")
}

val forgeOutput = layout.buildDirectory.dir("generated/forge")
val generateForge by tasks.registering(JavaExec::class) {
    classpath = forgeCompiler
    mainClass.set("MainKt")
    inputs.dir("src/main/forge")
    outputs.dir(forgeOutput)
    doFirst { delete(forgeOutput) }
    args("-f", file("src/main/forge/pocket.forge").absolutePath,
         "-d", forgeOutput.get().asFile.absolutePath, "-p", "pocket")
}

kotlin.sourceSets.main { kotlin.srcDir(forgeOutput) }
tasks.named("compileKotlin") { dependsOn(generateForge) }

application {
    mainClass.set("pocket.MainKt")
}
```

The arguments of the task are the ones you would give `forge` on the command line. `-f` names the file to compile,
`-d` the output directory and `-p` the package of the generated code.

## The two source files

Create `src/main/forge/pocket.forge` with a single declaration for now:

```
// pocket.forge: a pocket calculator

node Expr
```

and the driver, `src/main/kotlin/pocket/Main.kt`:

```kotlin
package pocket

fun main() {
    println("Pocket is ready")
}
```

## Running it

```
./gradlew run
```

The first run downloads Kotlin and takes a while. Then you see the Forge compiler at work, `wrote kotlin to
.../build/generated/forge/pocket.kt`, and the driver's `Pocket is ready`. Have a look at the generated file if you are
curious. It contains an interface `Expr` and a small runtime that the rest of the tutorial will make use of. You never
edit this file; it is rewritten on every build.

From now on the cycle is always the same: change `pocket.forge` (and sometimes `Main.kt`), then `./gradlew run`. If
the `.forge` file has an error, the build stops and Forge prints it with its line and column. A node declared as
`node Num(digits: str): Exprr` on line 4, for example, gives
`[pocket.forge:4:23] error E006: interface node 'Exprr' not found`.

---

← [User guide](README.md) · Next: [The tree and its first attribute](02-tree.md) →
