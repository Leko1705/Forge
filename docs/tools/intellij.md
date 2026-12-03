[Forge documentation](../README.md) › The IntelliJ plugin

# The IntelliJ plugin

[forge-intellij](../../forge-intellij) is a plugin for IntelliJ IDEA and the other IntelliJ-based IDEs, version 2026.2
or newer, for `.forge` files. It runs the Forge compiler itself on the file being edited, so the editor sees exactly
what `forge` sees: the same errors, the same resolution of names, the same types.

## Installing

Build the plugin in the Forge repository:

```
./gradlew :forge-intellij:buildPlugin   # forge-intellij/build/distributions/forge-intellij-<version>.zip
```

and install the zip with Settings | Plugins | ⚙ | Install Plugin from Disk. `./gradlew :forge-intellij:runIde` starts
a separate IDE with the plugin installed, which is handy for trying changes to the plugin. The build downloads the
IntelliJ Platform from JetBrains.

## Creating a project

File | New | Project... | Forge creates a project with a Gradle build. You choose a sample, an expression language
with attributes and a parser, or an empty program, and the target language and package. The build runs the Forge
compiler that comes with the plugin, copied to `lib/forge-compiler.jar`, on the files in `src/main/forge`. For Kotlin
it compiles the generated code together with `src/main/kotlin`, and `./gradlew run` runs it. If the IDE has the Gradle
plugin, the build is imported right away.

To compile a single file without a build, use a Forge run configuration: right click a `.forge` file and choose Run,
or click the run icon next to its first declaration. The configuration has the options of the
[command line compiler](command-line.md), and the positions in the compiler's messages are links to the code.

## Reading code

Names are colored by what the compiler resolves them to: nodes, records and enums, type references and builtin
types, attributes, functions and their calls, constants, ports and graphs, parsers, rules and `@` annotations,
modules and traits, parameters, lambda parameters and `where` bindings. Computed values are in italics wherever
they appear, so `this.type`, an attribute, looks different from `this.left`, a child. The expressions inside strings
are code too. The colors are in Settings | Editor | Color Scheme | Forge.

Hovering over a name, or pressing `Ctrl+Q`, shows its documentation: the signature, highlighted, the `/** ... */`
comment before the declaration, rendered as Markdown with links for `[name]`, what kind of declaration it is, the
type of variables, and how it relates to other declarations. With Render Doc Comments switched on, the editor shows
documentation comments rendered in place.

Ctrl+Click on a name goes to its declaration, also into imported files and into the standard library. Ctrl+Click on a
declaration, Find Usages (`Alt+F7`) and Rename (`Shift+F6`) find its uses. Since the names are resolved by the
compiler's analysis, a file that has syntax errors resolves nothing until they are fixed.

The gutter shows how declarations relate, as it does for implementations and overrides in Java and Kotlin: between
interface nodes and the nodes that implement them, between a `syn` declaration and the equations of the nodes below
it, between a `circular` attribute and its overrides, between `inh attr` and its `inh Node.attr { ... }` equations,
and between an abstract rule and its alternatives. Find Usages of a declaration also lists its implementations and
their uses. Members of traits have arrows in both directions too: on each method, `val`, field or attribute that
implements a trait member for a type that satisfies the trait, and on the trait member itself, with all its
implementations.

The structure view (`Alt+7`) lists the declarations of the file, with the fields, children and enum constants of
types, the declarations of modules and the members of traits. Go to Symbol and Go to Class (`Ctrl+Alt+Shift+N`,
`Ctrl+N`) search the declarations of all `.forge` files. Declaration bodies, blocks in braces, block comments and
imports can be folded.

## Errors while typing

The plugin reports the syntax errors of the compiler's parser as you type, and the errors and warnings of its
analysis where the compiler reports them, with the imported files and the standard library taken into account. An
error in an imported file is shown on its `import`. A call of `TODO(...)` is not a warning, but it has the color of
TODO comments, as Kotlin's `TODO()` does.

## Writing code

Completion (`Ctrl+Space`, and on its own after `.` and `@`) offers what fits at the caret. After a dot these are the
members the compiler resolves for the type of the receiver: fields, attributes, `val`s, methods of the program and
the standard library, enum constants and rules. After `?.` they are those of the value that is not null. In
expressions it offers the locals in scope, constants, functions, nodes and records, and keywords. In type positions
it offers types, and in a declaration the nodes, attributes, parsers and rules it can name: `syn Num.` offers the
attributes that `Num` has to implement. In a `contrib`, completion knows the receiver chain, the collection
attributes of the target and the value so far. A function whose last parameter is a function is inserted with its
lambda, as in Kotlin, `xs.map { | }`, or `xs.fold(|) { acc, x -> }` with `Tab` moving between the arguments, the
lambda's parameters and its body.

Parameter info (`Ctrl+P`, and on its own after `(`) shows the parameters of functions, methods, constructors of nodes
and records and enum items, with the argument at the caret highlighted.

Quick fixes (`Alt+Enter`) repair many of the compiler's errors. A child or attribute used without `this.` gets it
added. A missing node, function, extension function or `val` can be created, with the types of the arguments and the
type expected where it is used; for a node, a `val` becomes a `syn` attribute. "Implement 'syn Expr.type'..." opens a
dialog like Implement Members in Kotlin and Java, where you choose which of the nodes that lack an equation get one.
"Add remaining cases" on a `match` over an enum adds a case for each item it misses, with its fields bound. Where the
compiler warns that a value is never null, the fixes replace `?.` with `.`, remove `?:` or `!!`, or remove a `?`
from a declared type. The new code is `TODO("not yet implemented")` wherever a value is needed, until you write it.

Reformat Code formats in the style of the examples: declarations at the start of a line, their further lines
indented once, the insides of brackets that span lines indented once more, and spaces after commas and around `=`,
`->`, `<-` and the comparison and logical operators. Enter indents in the same style. The plugin also matches braces,
comments lines out with `Ctrl+/` and pairs quotes.

## How it is built

The part of the editor support that does not depend on IntelliJ is in [forge-ide-core](../../forge-ide-core): the lexer
and parser as editors need them, the compiler's diagnostics, what names resolve to, the hierarchy of declarations,
completion, and the project template. The plugin adapts it to IntelliJ, and the [language server](vscode.md) is built
on the same code. See [Working on Forge](../development.md) for running its tests.

---

← [Targets and generated code](targets.md) · [Forge documentation](../README.md) · Next: [VS Code and the language server](vscode.md) →
