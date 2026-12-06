[Forge documentation](../README.md) › [User guide](README.md) › Reading source text: a parser

# 3. Reading source text: a parser

A language needs programs, not trees built by hand. In this chapter Pocket gets statements, a way to print, and a
parser that turns text into the tree. In Forge the parser is part of the same file as the tree and the attributes.
There is no separate grammar file, and no generator to run in between.

## Programs and statements

A Pocket program is a list of statements. For now there is one kind, `print`, which prints the value of an
expression. Add the nodes at the top of `pocket.forge`, before `node Expr`:

```
/** A program: statements, one after another. */
node Program(stmts: List<Stmt>)

node Stmt
node Print(value: Expr): Stmt
```

A field can hold a list of nodes, and each node in the list is a child. The `/** ... */` comment documents the
declaration, and editors show it when you hover over `Program`.

What a program prints is again an attribute. Each statement has some output, and the program's output is that of its
statements, one after another:

```
syn Stmt.output: List<str> = []
syn Print.output: List<str> = [this.value.value.str()]
syn Program.output: List<str> = this.stmts.flatMap { it.output }
```

This time the declaration on the interface has a value. `syn Stmt.output: List<str> = []` is a *default*: any
statement without an equation of its own prints nothing. `Print` overrides it with a list of one line, the value of
its expression as text. (`this.value` is the field holding the expression, and `.value` after it is the attribute we
wrote in the last chapter.) The program collects the lines of all statements with `flatMap` from the standard
library, and `{ it.output }` is a lambda, written as in Kotlin.

## The parser

Here is the whole parser. Add it at the end of the file:

```
parser Pocket skip '(\s|#[^\n]*)+' keywords 'print'

rule Pocket.program: Program -> stmts: stmt* { Program(stmts) }

rule Pocket.stmt: Stmt
rule Pocket.stmt: Print -> 'print' value: expr { Print(value) }

rule Pocket.number: str -> '\d+'

rule Pocket.expr: Expr
rule Pocket.expr: Num -> digits: number { Num(digits) }
rule Pocket.expr: Expr -> '\(' e: expr '\)' { e }
rule Pocket.expr: Expr @infixLeft(10) -> l: expr op: ('\+' | '-') r: expr { Binary(op, l, r) }
rule Pocket.expr: Expr @infixLeft(20) -> l: expr op: ('\*' | '/') r: expr { Binary(op, l, r) }
```

The first line declares a parser named `Pocket`. Between any two pieces of text it matches, it skips what the
`skip` pattern matches, here whitespace and comments from `#` to the end of the line. `keywords` lists the words that
are reserved; they will matter in the next chapter, when names appear.

Each `rule` defines what one part of the language looks like and what it produces. Its type is written after the
colon, and after the arrow comes a sequence of things to match. Text in single quotes is a regular expression, in
Java's syntax, so `'\d+'` is one or more digits and `'\('` a literal parenthesis. A name refers to another rule.
`label: thing` gives the result of a part a name, and the block in braces at the end, the *producer*, builds the
result from those names. `stmt*` matches any number of statements, and the producer of `program` receives them as a
list.

A rule like `rule Pocket.stmt: Stmt` with no arrow is *abstract*. It has no syntax of its own; instead, every
following `rule Pocket.stmt: ...` is one alternative of it, tried in order until one matches. `expr` is abstract in
the same way, and its alternatives include operators. `@infixLeft(10)` declares an alternative as an infix operator
with a precedence of 10 that groups to the left, so `1 - 2 - 3` means `(1 - 2) - 3`. Multiplication and division
have a precedence of 20, which binds more strongly, so `1 + 2 * 3` means `1 + (2 * 3)`. You don't need a separate
rule for each level of precedence, as you would in most grammars.

`number` is a rule of its own only so that error messages can name it. A rule that consists of a single regular
expression is a *token*, and when the parser fails it says "expected number" rather than showing the pattern.

The parser is a *packrat* parser: it remembers what each rule matched at each position, so trying alternatives one
after another stays fast, and left recursion such as `l: expr '\+' r: expr` works as written.

## Running a program

One last piece in the Forge file, a function that ties parsing and printing together:

```
/** Runs a Pocket program: what it prints. */
fun execute(source: str): List<str> = Pocket.program(source).output
```

`Pocket.program(source)` parses the whole text with the rule `program` and returns the `Program` node.

The driver now reads a file named on the command line. A program with a syntax error makes the parser throw a
`ParseException`, whose message says where and what was expected:

```kotlin
package pocket

import java.io.File

fun main(args: Array<String>) {
    val file = File(args[0])
    try {
        for (line in execute(file.readText())) println(line)
    } catch (e: ParseException) {
        println(e.message)
    }
}
```

The parser stops at the first syntax error. A grammar can also say how to go on after one, so that a compiler reports
all of them, or an editor gets a tree of a file the user is typing: see
[Error recovery](../reference/parsers.md#error-recovery).

Save a program as `three.pocket`:

```
# some arithmetic
print 1 + 2 * 3
print (1 + 2) * 3
print 100 / 7 - 4
```

in the project directory and run it, giving Gradle the name of the file:

```
./gradlew run --args=three.pocket
```

It prints `7`, `9` and `10`. If you delete the last `4`, you get `5:1: expected number or '(', found end of input`
instead: the line and column where the parser gave up and what it would have accepted there.

---

← [The tree and its first attribute](02-tree.md) · Next: [Variables: inherited attributes](04-variables.md) →
