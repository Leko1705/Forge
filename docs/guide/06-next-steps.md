[Forge documentation](../README.md) › [User guide](README.md) › Where to go from here

# 6. Where to go from here

You now have a working language with a parser, variables and error messages, and you have used the three kinds of
attributes that carry almost every compiler: synthesized attributes for what is computed from below, inherited
attributes for what comes from above, and collection attributes for what is gathered from everywhere. This chapter
shows a few directions to take from here.

## Pocket in other languages

Nothing in `pocket.forge` is specific to Kotlin. Compile it for Python instead:

```
forge -f pocket.forge -t python -d out
```

and `out/pocket.py` is the same language as a Python module:

```python
from pocket import execute

for line in execute(open("hello.pocket").read()):
    print(line)
```

With `-t javascript` you get an ES module that runs in Node.js or in the browser, so the same calculator can live on
a web page:

```javascript
import { execute } from "./pocket.js";
for (const line of execute(source)) console.log(line);
```

Java, C++, Rust and OCaml work the same way. Every target generates one file with no dependencies, and all targets
compute the same results. [Targets and generated code](../tools/targets.md) describes what each target looks like and
how a program in that language uses it.

## Ideas for extending Pocket

If you want to keep going with Pocket before moving on, here are a few exercises, in roughly increasing order of
effort.

Add unary minus. That is one more node and one more parser alternative, declared with `@prefix(30)` so that it binds
more strongly than the other operators. The [parsers reference](../reference/parsers.md) has the details.

Report a variable that is defined twice, or one that is defined but never used. Both are contributions to
`errors`. The second one needs to know, at each `Let`, whether a later statement reads the name, which you can find
with another synthesized attribute on `Program`.

Give Pocket types. Add strings with a `str` literal and a `+` that concatenates them, then a `syn Expr.type`
attribute that is computed like `value` and checked by contributions. The [expressions reference](../reference/expressions.md)
describes `match`, which is handy for comparing the types of the two operands.

Add blocks with their own scope, `{ let x = 1 print x }`, where variables defined inside are gone after the closing
brace. The environment of a block's statements is passed exactly like that of the program's; what the block hands
to the statement after it is the environment from before the block.

## The editor

Writing Forge is much more pleasant with editor support. The [IntelliJ plugin](../tools/intellij.md) shows the
compiler's errors as you type, completes attribute and field names after a dot, takes you to the declaration of
anything with a click, and has quick fixes. One of them generates the missing equations when you declare a new `syn`
attribute on `Expr`. [VS Code and other editors](../tools/vscode.md) get most of this through the language server.

## The rest of Forge

The tutorial left out several larger parts of the language, which you will want once your language grows.

*Graphs and flows* build control flow graphs from the tree, declaratively, with one `flow` per kind of statement.
*Circular attributes* compute data flow analyses such as liveness over those graphs as fixpoints. Both are
described in [Graphs and flows](../reference/graphs.md) and [Attributes](../reference/attributes.md).

*Child attributes* and *forwarding* let a node compute a new tree, for desugaring or for built-in declarations, that
is then a child like any other and gets attributes of its own. Lowering a language construct to a simpler one becomes
an attribute too.

*Binary parsers* read bytes instead of text, which is how Forge reads class files back in.

*Modules*, *traits* and *generics* organise larger programs. See [Files and modules](../reference/modules.md),
[Traits](../reference/traits.md) and [Types](../reference/types.md).

For an example of all of this working together, read about [Kiln](../examples/kiln.md), an imperative language with
functions, loops and type checking. Its compiler, written in two Forge files, produces JVM class files that `java`
runs.

---

← [Error messages: collection attributes](05-errors.md) · [User guide](README.md) · Next: [How Forge thinks](concepts.md) →
