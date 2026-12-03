[Forge documentation](README.md) › Working on Forge

# Working on Forge

This page is for working on Forge itself: the compiler, the editor support and the examples. You need a JDK 21 or
newer; Gradle is run through the wrapper in the repository.

## The repository

The compiler is the root project. Its grammar, an ANTLR grammar, is in `src/main/antlr`. The Kotlin sources in
`src/main/kotlin/com/leko/forge` are organised by the phases a program goes through: `parse` reads the files and their
imports, `enter` declares what they contain, `attr` types every expression, `analysis` checks the program (missing
equations, cycles, the coverage of `match`, nullability), `llir` lowers it to an intermediate representation and
optimizes it, and `gen` generates code for the seven targets. The runtimes that the generated code contains are in
`gen/KotlinRuntime.kt` for Kotlin and in `src/main/resources/forge/runtime` for the other targets.
The standard library, `std.forge`, is in `src/main/resources/forge`.

The other modules are the editor support. [forge-ide-core](../forge-ide-core) has what all editors share,
[forge-intellij](../forge-intellij) is the IntelliJ plugin, [forge-lsp](../forge-lsp) the language server, and
[forge-vscode](../forge-vscode) the VS Code extension. [examples/kiln](../examples/kiln) is the
[Kiln](examples/kiln.md) compiler with its drivers.

## Building and testing

```
./gradlew installDist     # the command line compiler, build/install/forge/bin/forge
./gradlew :jar            # the compiler as a jar, build/libs/Forge-1.0-SNAPSHOT.jar
./gradlew :test           # the compiler's tests
```

The tests compile the Forge programs in `src/test/forge` to Kotlin and run tests on the generated code. Among them,
`TargetsTest` generates the conformance program (`src/test/forge/conformance.forge`, which uses every feature), the
program of the language features (`src/test/forge/language.forge`) and the Kiln compiler for every other target. It
builds them with `python3`, `javac`, `g++`, `rustc`, `ocamlopt` and `node`, and compares what they compute with the
Kotlin target. A target whose toolchain is not installed is skipped. `KilnTest` compiles Kiln programs to class files
and runs them.

The editor support has its own tests:

```
./gradlew :forge-ide-core:test     # without an IDE
./gradlew :forge-lsp:test
./gradlew :forge-intellij:test     # in a headless IntelliJ
```

and the VS Code extension is tested with npm:

```
cd forge-vscode
npm test                                # the grammar, finding Java, the command line of the compiler
xvfb-run -a npm run test:integration    # in a VS Code it downloads (VSCODE_VERSION, default stable)
```

## The documentation

The documentation is the Markdown files in `docs`, which read as a small website on GitHub: every page starts with
the path to it and ends with links to the previous and next pages. When a feature changes, the
[language reference](reference/README.md) is the place to describe it. The [user guide](guide/README.md) should only
change when the tutorial's program would no longer compile or would print something else.

---

← [Kiln](examples/kiln.md) · [Forge documentation](README.md)
