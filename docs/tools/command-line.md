[Forge documentation](../README.md) › The command line compiler

# The command line compiler

`./gradlew installDist` in the Forge repository builds the compiler and a launcher script,
`build/install/forge/bin/forge`. It is called with the files to compile and options:

```
forge -f lang.forge -d out -p my.lang     # writes out/lang.kt in package my.lang
```

Forge checks the program first and prints its errors and warnings with file, line and column, such as
`[lang.forge:12:5] error E009: expected type 'int' but got str`. Only a program without errors is compiled, and the
last line says where the output went. If any file had errors, the exit code is 1, which stops a build that runs the
compiler.

## Options

`-f` names the files to compile, one or more. Each file is compiled on its own into its own output file, together
with the files it imports.

`-d` is the output directory, by default the current one, and `-o` the name of the output file without extension,
by default that of the input file.

`-t` chooses the target language: `kotlin` (the default), `java`, `python`, `cpp`, `rust`, `ocaml` or
`javascript`. What each one generates is described in [Targets and generated code](targets.md).

`-p` is the package of the generated code, or the namespace for C++.

`-opt` optimizes the program before code is generated, and `-keep` tells the optimizer what to keep. Both are
described below.

## Optimizing

With `-opt`, Forge simplifies the program before generating code, in the same way for every target.

*Constant folding* computes at compile time what can be computed there: arithmetic, comparisons and logic on
literals, string concatenation, `if` with a known condition, `?:`, `!!` and `== null` on literals, and `size`, `[i]`
and `in` on lists of literals. So `const limit = 4 * 3 + 1` becomes `13` where it is used. Nothing that fails at run
time, such as a division by zero or an index out of bounds, is folded.

*Dead code elimination* removes what is not used. Everything the compiled file declares itself is kept, but of the
files it imports only what is used: functions, attributes with their equations, graphs and parser rules. A program
that uses a large library file pays only for what it needs.

If the program around the generated code uses something that the Forge program itself does not, list it with
`-keep`, separated by commas: functions `f`, methods `Recv.g`, attributes `attr`, parsers `P` and rules `P.rule`. A
declaration in a module is named by its qualified name, as in `-keep jvm::ClassFile`, which the Kiln driver needs
because it reads class files back with a parser that the Kiln compiler itself never calls.

## In a build

The [user guide](../guide/01-setup.md) shows a Gradle build that runs the compiler as a task before Kotlin compilation,
and the [IntelliJ plugin](intellij.md) creates such builds for every target. The plugin also has a run configuration
that runs the compiler on a file inside the IDE, and the [VS Code extension](vscode.md) has a command for it.

---

← [The standard library](../reference/standard-library.md) · [Forge documentation](../README.md) · Next: [Targets and generated code](targets.md) →
