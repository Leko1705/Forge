# The Forge documentation

Forge is a language for writing compilers. You describe the language you want to build: the shape of its syntax
tree, the facts you want to know about that tree (types, values, scopes, errors, generated code), and a parser that
reads source text into it. Forge checks the description and turns it into an ordinary program in Kotlin, Java,
Python, C++, Rust, OCaml or JavaScript, which you call from the rest of your code.

The facts about the tree are written as *attributes*, the idea behind attribute grammars. You never write a tree
walk or decide in which order things are computed. You say what the type of an addition is, where a variable's scope
comes from, which errors each node reports, and Forge works out the order and caches every value. A small language
fits on one page, and a real one, such as the [Kiln](examples/kiln.md) compiler that produces JVM class files,
stays readable.

```
node Expr
node Num(n: int): Expr
node Add(left: Expr, right: Expr): Expr

syn Expr.value: int
syn Num.value: int = this.n
syn Add.value: int = this.left.value + this.right.value
```

## Where to start

If you are new to Forge, read [Getting started](getting-started.md) to build the compiler. Then work through the
[user guide](guide/README.md). It is a tutorial that builds a small calculator language, Pocket, one chapter at a
time: first its tree, then a parser, then variables, then error messages. By the end you will have used every central
idea of Forge, and the rest of the documentation will read as details.

If you already know what you are looking for, the [language reference](reference/README.md) describes every
construct of Forge, and the [standard library](reference/standard-library.md) lists the functions every program can
use.

## All pages

**[Getting started](getting-started.md)**: building the compiler, running it, and setting up a project.

**[User guide](guide/README.md)**: the ideas behind Forge and a step by step tutorial.

1. [Setting up a project](guide/01-setup.md)
2. [The tree and its first attribute](guide/02-tree.md)
3. [Reading source text: a parser](guide/03-parser.md)
4. [Variables: inherited attributes](guide/04-variables.md)
5. [Error messages: collection attributes](guide/05-errors.md)
6. [Where to go from here](guide/06-next-steps.md)

There is also [How Forge thinks](guide/concepts.md), a short overview of the model behind the language.

**[Language reference](reference/README.md)**: everything Forge has.

- [Declarations](reference/declarations.md): nodes, records, enums, functions, properties, constants
- [Types](reference/types.md): builtin types, collections, optional values, generics, tuples
- [Expressions](reference/expressions.md): operators, `if`, `match`, `where`, strings, null safety
- [Functions and lambdas](reference/functions.md): generic functions, function values, operator functions
- [Traits](reference/traits.md): bounded type parameters
- [Files and modules](reference/modules.md): `import`, `mod` and `use`
- [Attributes](reference/attributes.md): `syn`, `inh`, `coll`, `circular`, `child` and forwarding
- [Graphs and flows](reference/graphs.md): control flow graphs built from the tree
- [Parsers](reference/parsers.md): packrat parsers for text and binary input
- [The standard library](reference/standard-library.md)

**Tools**: using Forge.

- [The command line compiler](tools/command-line.md)
- [Targets and generated code](tools/targets.md)
- [The IntelliJ plugin](tools/intellij.md)
- [VS Code and the language server](tools/vscode.md)

**Examples**: [Kiln](examples/kiln.md), a language compiled to JVM class files, written entirely in Forge.

**[Working on Forge](development.md)**: building and testing the compiler and the editor support.

---

Next: [Getting started](getting-started.md) →
