[Forge documentation](../README.md) › [User guide](README.md) › The tree and its first attribute

# 2. The tree and its first attribute

Every compiler works on a tree. The parser builds it from the source text, and everything after that (checking
types, resolving names, generating code) is a matter of looking at the tree and computing things about it. In Forge
you start by declaring what that tree looks like.

## Nodes

Pocket's expressions are numbers and the four operations of arithmetic. Replace the contents of `pocket.forge` with:

```
// pocket.forge: a pocket calculator

node Expr
node Num(digits: str): Expr
node Binary(op: str, left: Expr, right: Expr): Expr
```

A `node` with a parameter list is a kind of node you can create. `Num` has one field, the digits of the number as
they were written, and `Binary` has an operator and two operands. A `node` without a parameter list, like `Expr`, is
an *interface node*: you never create an `Expr` itself, but `Num` and `Binary` both say `: Expr`, so they are
expressions and can be used wherever an `Expr` is expected. That is how `left` and `right` can hold either a number or
another operation.

Fields whose type is a node are the *children* of a node. The tree of `1 + 2 * 3` has a `Binary` at the top whose
right child is another `Binary`. Fields of other types, like `op` and `digits`, are plain values stored in the node.
Forge keeps track of the parent of every node too, which becomes important in [chapter 4](04-variables.md).

## A synthesized attribute

Now the interesting part. The value of an expression is something we want to know about every `Expr`, so we declare
it as an *attribute*. Add this to the file:

```
syn Expr.value: int
syn Num.value: int = this.digits.toInt()
syn Binary.value: int = match this.op {
    "+" -> l + r
    "-" -> l - r
    "*" -> l * r
    _ -> if r == 0 then 0 else l / r
} where l = this.left.value, r = this.right.value
```

The first line declares that every expression has a `value`, an `int`. It has no `=`, so it is abstract, and each
kind of expression must say how its value is computed. The next two lines are those *equations*. `this` is the node
the attribute is computed for. A `Num`'s value is its digits converted to a number, using the `toInt` function of the
[standard library](../reference/standard-library.md). A `Binary` looks at its operator with `match` and combines the
values of its two children. The `where` at the end names two values that the whole expression before it can use.
Division by zero gives 0 for now; [chapter 5](05-errors.md) turns it into an error message.

Attributes declared with `syn` are called *synthesized*: their value is computed from the node itself and from its
children, so information flows up the tree, from the leaves to the root. Notice what you did not write. There is no
function that walks the tree, no `visit` method, no decision about the order in which nodes are processed. Each
equation only says what one value is, in terms of other values. Forge finds the order, computes an attribute the
first time it is read, and caches the result, so reading `value` twice does not compute it twice.

Forge also checks the equations. If you forget the equation for `Binary`, the compiler stops with
`Synthetic attribute 'Expr.value' is not implemented for Binary`. If an equation returns a `str` where an `int` is declared, that is a type error, and
if two attributes depend on each other in a circle, Forge says so instead of letting the generated code loop
forever.

## Using it from Kotlin

Every node is a Kotlin class in the generated code, and every attribute a property. Change `Main.kt` to build the tree
of `1 + 2 * 3` by hand and print its value:

```kotlin
package pocket

fun main() {
    // 1 + 2 * 3, built by hand
    val expr = Binary("+", Num("1"), Binary("*", Num("2"), Num("3")))
    println(expr.value)
}
```

Run it with `./gradlew run` and it prints `7`.

Building trees by hand gets old quickly, of course. In the next chapter Forge builds them for us from text.

---

← [Setting up a project](01-setup.md) · Next: [Reading source text: a parser](03-parser.md) →
