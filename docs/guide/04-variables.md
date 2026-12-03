[Forge documentation](../README.md) › [User guide](README.md) › Variables: inherited attributes

# 4. Variables: inherited attributes

So far every value has been computed from below: a node looks at its children. Variables are different. What `width`
means in `print width * height` depends on the `let` statements *before* it, which are not its children but its
siblings, further up and to the left in the tree. This chapter introduces the second kind of attribute, which passes
information down the tree.

## Let and Var

Two new nodes, a statement that defines a variable and an expression that reads one:

```
node Let(name: str, value: Expr): Stmt
node Var(name: str): Expr
```

Add `Let` after `node Stmt` and `Var` after `node Num`. The parser gets the matching rules. `let` becomes a keyword
next to `print`, and names are a token of their own:

```
parser Pocket skip '(\s|#[^\n]*)+' keywords 'let' 'print'

rule Pocket.stmt: Let -> 'let' name: ident '=' value: expr { Let(name, value) }

rule Pocket.ident: str -> '[A-Za-z_]\w*'

rule Pocket.expr: Var -> name: ident { Var(name) }
```

Change the existing `parser` line, put the `Let` alternative next to the `Print` one, `ident` next to `number`, and
the `Var` alternative after the one for `Num`. Because `let` and `print` are keywords, the pattern of `ident` never
matches them, so `print x` is a print statement and not a variable named `print` followed by `x`.

## The environment

Each statement needs to know the variables defined before it. Call that its *environment*, a map from names to
values. An attribute that a node receives from its parent is declared with `inh`, for *inherited*:

```
inh env: Map<str, int> = {:}
inh Program.env {
    stmts[i] <- if i == 0 then {:} else this.stmts[i - 1].envAfter
}
```

The first line declares the attribute `env` for every node, of type `Map<str, int>`. The value after `=` is the one a
node gets when no ancestor says otherwise, so the root of a tree starts with the empty map `{:}`.

The second line is where the value comes from. It is written at the *parent*, the `Program`, and gives a value for
each of its children. `stmts[i] <-` means "for the statement at index `i`". Inside the braces, `this` is the program,
not the statement. The first statement gets the empty environment, and every other statement gets the environment as
it is after the statement before it.

A node that has no equation for its children passes its own value on. A `Print` statement says nothing about `env`,
so its expression sees the same environment as the statement itself, and so does every node below that expression.
That is why `Var` can simply read `this.env`, however deep in an expression it sits.

What the environment is *after* a statement is a synthesized attribute again:

```
syn Stmt.envAfter: Map<str, int> = this.env
syn Let.envAfter: Map<str, int> = this.env ++ {this.name: this.value.value}
```

Most statements leave the environment as it is. A `Let` adds its variable, with the value of its expression, using
`++` on maps. If the name is already in the map, the new value replaces the old one.

Finally the value of a variable is looked up in its environment:

```
syn Var.value: int = if this.name in this.env then this.env[this.name] else 0
```

A variable that was never defined is 0 for the moment. The next chapter makes it an error.

## How it fits together

Stand back for a moment and look at what you wrote. Values flow down from the program to each statement (`env`), up
from each `let` to the end of the statement (`envAfter`), and across to the next statement through the equation at
the program. Forge works out that `stmts[2].env` needs `stmts[1].envAfter`, which needs the value of the expression
in `stmts[1]`, which needs `stmts[1].env`, and so on, and computes each of them once. The same pattern, a scope passed
from statement to statement through the parent, is how the [Kiln](../examples/kiln.md) compiler handles blocks of
local variables.

## Running it

Save the program from the start of the guide as `hello.pocket`:

```
# the area of a rectangle
let width = 6
let height = 7
print width * height
let half = width * height / 2
print half - 1
```

`./gradlew run --args=hello.pocket` prints `42` and `20`.

---

← [Reading source text: a parser](03-parser.md) · Next: [Error messages: collection attributes](05-errors.md) →
