[Forge documentation](../README.md) › [Language reference](README.md) › Diagnostics

# Diagnostics

A compiler's errors and warnings are its main output for a user. Forge has a standard structure for them in the
standard library, rules that report them from attributes, and functions that collect and print them. They all work
the same in every target, and the parse errors of [error recovery](parsers.md#error-recovery) are part of the same
list.

```
use diag

error Var if this.decl == null: "unknown name '${this.name}'" code "E001"
warning Let if !this.used: "'${this.name}' is never used"
info Call if this.args.size > 8: "a call with ${this.args.size} arguments"

fun check(source: str): List<str> =
    diagnosticsOf(result.value, result.errors).map { it.format(source) }
    where result = Lang.programWithErrors(source, "main.lang")
```

```
main.lang:3:7: error[E001]: unknown name 'y'
print y + 1;
      ^
```

## The structure

The types are in the module `diag` of the standard library, so they don't clash with types of the same names in a
program: write `diag::Diagnostic`, or `use diag` and then `Diagnostic`.

```
enum Severity { ERROR, WARNING, INFO }
record Diagnostic {
    severity: Severity,
    code: str?,                    // "E001", or null
    message: str,
    span: Span?,                   // where; null for a node that was not parsed
    related: List<(Span, str)>,    // other places that explain it
    fixes: List<Fix>
}
record Fix { title: str, edits: List<Edit> }   // a change that fixes the problem
record Edit { span: Span, text: str }          // replace the text of span with text
```

## Rules

`error N if condition: message` reports a diagnostic at every node of type `N` for which the condition holds. `warning`
and `info` report the other severities, and `code "..."` after the message gives a code. The condition, the message
and the code are expressions about `this`, the node, like the equation of a `syn` attribute of `N`. A rule on an
interface node applies to all nodes that implement it. The span of the diagnostic is that of the node, so the message
points at the `Var`, the `Let` or the `Call`.

`error`, `warning`, `info` and `code` are keywords only here; elsewhere they are names.

The rules are equations of the attribute `reported` that the standard library declares on every node:

```
syn Vertex.reported: List<diag::Diagnostic> = []
```

A diagnostic with related positions or fixes is written as an equation of `reported` by hand. The rules of a node
add their diagnostics after those of the nearest such equation of the node or the types it implements:

```
syn Assign.reported: List<diag::Diagnostic> =
    if this.target.isConstant then [diag::Diagnostic(diag::Severity.ERROR, "E004", "assignment to a constant",
        spanOf(this), [(spanOf(this.target.decl)!!, "declared here")],
        [diag::Fix("declare it with var", [diag::Edit(spanOf(this.target.decl.keyword)!!, "var")])])]
    else []
```

## Collecting and printing

`diag::diagnosticsOf(root, errors)` returns the diagnostics of the tree `root` and the syntax `errors` of its parse,
in the order of the input (diagnostics without a span first). Pass the `value` and `errors` of a `ParseResult`, or a
tree and `[]`; `root` may be `null`, when the input could not be recovered.

The diagnostics of error nodes and of the nodes inside them are left out: the syntax error already explains what is
wrong there, and an unknown name in a half parsed statement would only repeat it. Error nodes are the nodes that the
producers of `recover` make; their attribute `isErrorNode` is `true`.

To print a diagnostic:

- `d.headline()` is the first line: `main.lang:3:7: error[E001]: unknown name 'y'`, without the source name if the
  span has none and without the position if there is no span.
- `d.format(source)` adds the line of `source` the diagnostic is in, with `^` under its span (up to the end of that
  line; tabs are kept so that the carets line up), and a line per related position:
  `  main.lang:1:5: note: declared here`. With an empty `source` it leaves out the line.
- `e.diagnostic()` makes a `Diagnostic` of a `ParseError`.

Nodes are visited with `childrenOf(node)`, which returns the children of a node in the order of its fields: the nodes
in them, also inside lists.

---

← [Parsers](parsers.md) · [Language reference](README.md) · Next: [The standard library](standard-library.md) →
