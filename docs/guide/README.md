[Forge documentation](../README.md) › User guide

# User guide

This guide teaches Forge by building a language with it. The language is called **Pocket**, a pocket calculator
with variables. A Pocket program looks like this:

```
# the area of a rectangle
let width = 6
let height = 7
print width * height
let half = width * height / 2
print half - 1
```

Running it prints `42` and `20`. A program that uses a variable it never defined, or divides by zero, gets an error
message with the line where it happened, as a real compiler would give.

Pocket is small, but building it touches every central part of Forge. You describe a syntax tree, compute values on
it with attributes, write a parser, pass scopes down the tree, and collect error messages from all over it. Each
chapter adds one of these to a working program, and at the end of each chapter you run it.

## The chapters

1. [Setting up a project](01-setup.md): a Gradle build that runs the Forge compiler and a Kotlin `main` that uses
   what it generates.
2. [The tree and its first attribute](02-tree.md): nodes for expressions, and a synthesized attribute that computes
   their values.
3. [Reading source text: a parser](03-parser.md): a parser declared in Forge, operators with precedences, and
   statements that print.
4. [Variables: inherited attributes](04-variables.md): `let`, and how information flows from a node to the nodes
   below it.
5. [Error messages: collection attributes](05-errors.md): gathering diagnostics from the whole tree, with line
   numbers.
6. [Where to go from here](06-next-steps.md): other target languages, the editor, and the larger parts of Forge
   the tutorial does not cover.

You don't need to know attribute grammars, parser generators or compiler construction to follow along. Some
familiarity with a language like Kotlin, Java or TypeScript helps, because Forge's expressions look much like
Kotlin's.

If you prefer to read about the model before writing code, [How Forge thinks](concepts.md) explains the ideas behind
the language in a few pages. You can also read it after the tutorial, when the ideas have something to hold on to.

---

← [Getting started](../getting-started.md) · Next: [Setting up a project](01-setup.md) →
