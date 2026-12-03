[Forge documentation](README.md) › Getting started

# Getting started

Forge is a compiler that runs on the JVM, so all you need to build and run it is a JDK, version 21 or newer. The
programs Forge generates have no dependencies beyond the standard library of their language. The Kotlin code needs
the Kotlin standard library, the Python code needs Python 3, and so on.

## Building the compiler

Clone the repository and let Gradle build the command line tool:

```
git clone https://github.com/Leko1705/Forge.git
cd Forge
./gradlew installDist
```

This puts a launcher script at `build/install/forge/bin/forge` (and `forge.bat` for Windows). Add that directory to
your `PATH` if you like; the rest of the documentation simply writes `forge`.

## Compiling a first file

Put this in a file called `hello.forge`:

```
node Greeting(name: str)

syn Greeting.text: str = "Hello, ${this.name}!"
```

It declares one kind of tree node, `Greeting`, with one field, and one attribute, `text`, that is computed from it.
Compile it:

```
forge -f hello.forge -d out -p hello
```

Forge checks the file, reports what it finds, and writes `out/hello.kt`, a Kotlin file in the package `hello`. In it
there is a class `Greeting` with a property `text`, so a Kotlin program can write
`println(Greeting("world").text)` and see `Hello, world!`.

The same file can become a different language with `-t`, for example `forge -f hello.forge -d out -t python` writes
`out/hello.py`. [The command line compiler](tools/command-line.md) describes all the options and
[Targets and generated code](tools/targets.md) describes what each target produces.

## A project with a build

For anything larger than a test you will want the Forge compiler to run as part of a build, so that changing the
`.forge` file regenerates the code and compiles it together with the program that uses it. The
[first chapter of the user guide](guide/01-setup.md) walks through such a Gradle project for Kotlin step by step.

If you use IntelliJ IDEA, the [Forge plugin](tools/intellij.md) can create that project for you: File | New |
Project... | Forge. It offers a sample language or an empty program, lets you choose the target, and sets up a Gradle
build that runs the compiler bundled with the plugin.

## Editor support

Forge comes with support for two editors. Both use the compiler itself, so what the editor shows is exactly
what `forge` reports. The [IntelliJ plugin](tools/intellij.md) has highlighting, errors while you type, navigation,
completion, quick fixes and refactorings. For [VS Code and other editors](tools/vscode.md) there is a language server
with diagnostics, completion, navigation and hover documentation, and a VS Code extension that runs it.

## What next

The [user guide](guide/README.md) is the best way to learn the language. It builds a complete little language in six
short chapters.

---

[Forge documentation](README.md) · Next: [User guide](guide/README.md) →
