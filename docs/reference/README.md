[Forge documentation](../README.md) › Language reference

# Language reference

The reference describes the whole Forge language, one topic per page. Unlike the [user guide](../guide/README.md),
it does not build anything up step by step. Each page can be read on its own, and the examples are short fragments
rather than complete programs.

A Forge program is one or more `.forge` files. Each file is a list of top level declarations, which may appear in any
order: a declaration can use one that comes later in the file or in another file it imports. Comments are written
`// to the end of the line` and `/* between markers */`. A comment that starts with `/**` directly before a
declaration documents it, in Markdown, and editors show it on hover.

## Pages

[Declarations](declarations.md) covers the things a program declares apart from attributes, graphs and parsers:
nodes and interface nodes, records, enums, functions and methods, properties (`val`), constants and declarations
implemented outside Forge (`ext`).

[Types](types.md) lists the builtin types, the collection types and their literals, optional types, `long` and
`Nothing`, and generic records, enums and tuples.

[Expressions](expressions.md) describes operators, `if`, `match` with its coverage checks, `where` bindings, strings
with embedded expressions, and null safety: safe calls, `?:`, `!!` and smart casts.

[Functions and lambdas](functions.md) is about generic functions, function types and lambdas, trailing lambdas as in
Kotlin, and operator functions.

[Traits](traits.md) explains bounded type parameters and the traits that describe what a type must have.

[Files and modules](modules.md) covers `import` and the namespaces `mod` and `use`.

[Attributes](attributes.md) is the heart of Forge: synthesized, inherited, collection, circular and child attributes,
and forwarding.

[Graphs and flows](graphs.md) describes the graph types and the declarative construction of control flow graphs from
the tree.

[Parsers](parsers.md) covers text and binary parsers, operators with precedences, error messages and error recovery.

[Diagnostics](diagnostics.md) describes the standard structure of errors and warnings, the `error N if ...` rules that
report them, and how to collect and print them.

[The standard library](standard-library.md) lists the functions and properties that every program can use.

---

← [How Forge thinks](../guide/concepts.md) · [Forge documentation](../README.md) · Next: [Declarations](declarations.md) →
