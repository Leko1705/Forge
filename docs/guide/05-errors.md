[Forge documentation](../README.md) › [User guide](README.md) › Error messages: collection attributes

# 5. Error messages: collection attributes

A real language tells you when a program is wrong. Pocket has two kinds of mistakes worth reporting: using a
variable that was never defined, and dividing by zero. Both are found at a node somewhere deep in the tree, a `Var`
or a `Binary`, but the list of all errors belongs to the program as a whole. Synthesized attributes could carry the
errors up level by level, with every kind of node adding those of its children, but that is tedious and easy to get
wrong. Forge has a third kind of attribute for exactly this situation.

## Collecting from the whole tree

A *collection attribute* is declared with `coll` and an initial value:

```
coll Program.errors: List<str> = []
```

Any node in the tree can then *contribute* to it. Before we can write a contribution, though, a `Var` needs a way to
reach the program it belongs to. That is a job for an inherited attribute, like the environment in the last chapter:

```
inh program: Program? = null
inh Program.program { stmts[i] <- this }
```

The program hands itself to its statements, and from there it is passed down to every node below them. The type is
`Program?`, a `Program` or `null`. A node that is not inside a program at all, such as an expression built on its own
in Kotlin, has no program to give it, so the default must be `null`. Now the contributions:

```
contrib Var -> this.program!!.errors =
    if this.name in this.env then errors else errors ++ ["line $line: unknown variable '${this.name}'"]
    where line = spanOf(this)?.line ?: 0
contrib Binary -> this.program!!.errors =
    if this.op == "/" && this.right.value == 0 then errors ++ ["line $line: division by zero"] else errors
    where line = spanOf(this)?.line ?: 0
```

Read the first one as "every `Var` contributes to the `errors` of its program". After the `=` comes the new value of
the collection. Inside it, `errors` is the value so far, and the contribution returns it either unchanged or with one
more message. Forge goes through the tree in order and applies every contribution in turn, starting with the initial
value `[]`, so the messages come out in the order of the source. (If you'd rather call the value so far something
else, name it: `contrib Var -> this.program!!.errors as found = found ++ [...]`.)

`this.program!!` says that the program is not `null` here, which is true for every node the parser produced. If it
were `null` after all, the generated code would stop with an error at that point.

## Where in the source

`spanOf(this)` returns where the parser found a node: its line and column, its offset and length, and the text. Its
type is `Span?`, because a node built by hand rather than by the parser has no position. `spanOf(this)?.line` is a
*safe call*: it is the line if there is a span and `null` if there isn't, and `?: 0` replaces that `null` with 0.
`"line $line: ..."` puts the value of `line` into the string, as `${...}` does for any expression.

## Errors or output

Finally `execute` decides what to show. If there are errors, the output is not worth printing:

```
/** Runs a Pocket program: what it prints, or its errors. */
fun execute(source: str): List<str> =
    if program.errors.size > 0 then program.errors else program.output
    where program = Pocket.program(source)
```

The `where` parses the source once and names the result, which both branches use. Try it on a program with
mistakes, `bad.pocket`:

```
let x = 4
print x / 0
print y + 1
```

`./gradlew run --args=bad.pocket` prints

```
line 2: division by zero
line 3: unknown variable 'y'
```

while `hello.pocket` still prints `42` and `20`.

Collecting messages by hand shows how collection attributes work. For the errors of a real language, the standard
library has a shorter way, with severities, codes, positions and printing included:
`error Var if !(this.name in this.env): "unknown variable '${this.name}'"` and `diag::diagnosticsOf(program, [])`;
see [Diagnostics](../reference/diagnostics.md).

## The whole program

That's Pocket finished. Here is the complete `pocket.forge`. The parts are in the order they were introduced, but
Forge doesn't mind any order: a declaration can use another one that comes later in the file.

<details>
<summary>pocket.forge</summary>

```
// pocket.forge: a pocket calculator with variables

/** A program: statements, one after another. */
node Program(stmts: List<Stmt>)

node Stmt
node Let(name: str, value: Expr): Stmt
node Print(value: Expr): Stmt

node Expr
node Num(digits: str): Expr
node Var(name: str): Expr
node Binary(op: str, left: Expr, right: Expr): Expr

// ---- values ----

syn Expr.value: int
syn Num.value: int = this.digits.toInt()
syn Var.value: int = if this.name in this.env then this.env[this.name] else 0
syn Binary.value: int = match this.op {
    "+" -> l + r
    "-" -> l - r
    "*" -> l * r
    _ -> if r == 0 then 0 else l / r
} where l = this.left.value, r = this.right.value

// ---- variables ----

inh env: Map<str, int> = {:}
inh Program.env {
    stmts[i] <- if i == 0 then {:} else this.stmts[i - 1].envAfter
}

syn Stmt.envAfter: Map<str, int> = this.env
syn Let.envAfter: Map<str, int> = this.env ++ {this.name: this.value.value}

// ---- output ----

syn Stmt.output: List<str> = []
syn Print.output: List<str> = [this.value.value.str()]
syn Program.output: List<str> = this.stmts.flatMap { it.output }

// ---- errors ----

inh program: Program? = null
inh Program.program { stmts[i] <- this }

coll Program.errors: List<str> = []
contrib Var -> this.program!!.errors =
    if this.name in this.env then errors else errors ++ ["line $line: unknown variable '${this.name}'"]
    where line = spanOf(this)?.line ?: 0
contrib Binary -> this.program!!.errors =
    if this.op == "/" && this.right.value == 0 then errors ++ ["line $line: division by zero"] else errors
    where line = spanOf(this)?.line ?: 0

// ---- syntax ----

parser Pocket skip '(\s|#[^\n]*)+' keywords 'let' 'print'

rule Pocket.program: Program -> stmts: stmt* { Program(stmts) }

rule Pocket.stmt: Stmt
rule Pocket.stmt: Let -> 'let' name: ident '=' value: expr { Let(name, value) }
rule Pocket.stmt: Print -> 'print' value: expr { Print(value) }

rule Pocket.ident: str -> '[A-Za-z_]\w*'
rule Pocket.number: str -> '\d+'

rule Pocket.expr: Expr
rule Pocket.expr: Num -> digits: number { Num(digits) }
rule Pocket.expr: Var -> name: ident { Var(name) }
rule Pocket.expr: Expr -> '\(' e: expr '\)' { e }
rule Pocket.expr: Expr @infixLeft(10) -> l: expr op: ('\+' | '-') r: expr { Binary(op, l, r) }
rule Pocket.expr: Expr @infixLeft(20) -> l: expr op: ('\*' | '/') r: expr { Binary(op, l, r) }

/** Runs a Pocket program: what it prints, or its errors. */
fun execute(source: str): List<str> =
    if program.errors.size > 0 then program.errors else program.output
    where program = Pocket.program(source)
```

</details>

---

← [Variables: inherited attributes](04-variables.md) · Next: [Where to go from here](06-next-steps.md) →
