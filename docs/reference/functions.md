[Forge documentation](../README.md) › [Language reference](README.md) › Functions and lambdas

# Functions and lambdas

How functions and methods are declared is described under [Declarations](declarations.md#functions-and-methods).
This page covers what makes them flexible: type parameters, functions as values, and operators.

## Generic functions

Type parameters are written after `fun`, and they are inferred at every call from the receiver and the arguments:

```
fun <T> firstOf(xs: List<T>, otherwise: T): T = match xs { first :: _ -> first  _ -> otherwise }
fun <T> List<T>.second(): T? = if this.size > 1 then this[1] else null
firstOf([], "y")              // a str: the empty list is a List<str>, as "y" says
```

A generic method applies to every receiver it fits: `List<T>.second()` applies to a `List<int>` just as to a
`List<Expr>`. A method declared for a specific receiver, such as `List<int>.second()`, comes before the generic one.
Type parameters can be restricted with bounds, `fun <T: Comparable>`, which [Traits](traits.md) describes.

## Functions as values

A function type is written `(int, str) -> bool`, and `() -> int` takes nothing. A lambda is written in braces,
`{ x, y -> x + y }`. The types of its parameters come from where it is used, as in `xs.map({ x -> x * 2 })`, or are
written out, `{ x: int -> x * 2 }`.

A function value is called like a function, `f(x)`. That also works for a field of a record that holds a function,
`r.handler(x)`, and for any expression in parentheses, `(make())(x)`. A top level function is a value too, so
`xs.map(double)` passes the function `double`; a generic one gets its type arguments from the type expected there.

Lambdas see the parameters, local bindings and `this` of the place where they are written, also in the equations of
attributes: `syn Add.scaled: (int) -> int = { k -> k * this.value }`. Function values cannot be compared with `==`.

```
fun twice(f: (int) -> int, x: int): int = f(f(x))
fun adder(n: int): (int) -> int = { x -> x + n }
fun <A, B, C> compose(f: (A) -> B, g: (B) -> C): (A) -> C = { x -> g(f(x)) }
twice(adder(3), 1)                                    // 7
[3, 1, 2].map({ x -> x * x }).filter({ x -> x > 1 })  // [9, 4]
```

## Trailing lambdas

As in Kotlin, a lambda that is the last argument of a call can follow the parentheses, `xs.map() { x -> x * 2 }`. If
there are no other arguments the parentheses can go too, `xs.map { x -> x * 2 }`, and with other arguments they stay
before the lambda: `xs.fold(0) { acc, x -> acc + x }`.

A lambda written this way can leave out its parameters and the arrow. If a function of one parameter is expected, it
then has one parameter called `it`: `xs.map { it * 2 }`, `xs.filter { it > 0 }`. Otherwise it has none, as in
`run { 42 }` for a function `run(f: () -> int)`. Inside parentheses a lambda always needs its arrow, because `{ x }` there is a set with one element.

```
fun repeat(n: int, f: (int) -> str): str = [0:n].fold("") { acc, i -> acc + f(i) }
repeat(3) { i -> "<${i}>" }                            // "<0><1><2>"
[1, 2, 3].map { it * 10 }.filter { it > 10 }           // [20, 30]
names.joinWith(", ") { it.upper() }
```

In Kotlin a function value is a Kotlin function type such as `(Int) -> Int`. In the other targets it is a value of
the runtime: `__Fn` in Java, `rt::fn` in C++, `rt::func` in Rust, `Fn` in OCaml, and a plain function in Python and
JavaScript.

## Operator functions

`op fun` makes an operator work for a type, as in Kotlin. The builtin meaning of an operator always comes first, so
operator functions are for the types that have none, such as records, nodes and enums, and for builtin types where
an operator does not apply.

```
record Vec { x: int, y: int }
op fun Vec.plus(o: Vec): Vec = Vec(this.x + o.x, this.y + o.y)      // a + b
op fun Vec.get(i: int): int = if i == 0 then this.x else this.y     // v[i]
op fun Vec.compareTo(o: Vec): int = this.x - o.x                     // a < b is a.compareTo(b) < 0
op fun str.times(n: int): str = [0:n].fold("") { acc, _ -> acc + this }  // "ab" * 3
```

Each operator is implemented by a function of a particular name:

| Operator               | Function                                  |
|------------------------|-------------------------------------------|
| `+ - * / % ++`         | `plus minus times div rem concat`         |
| `<< >> >>>`            | `shl shr ushr`                            |
| `< > <= >=`            | `compareTo(other): int`                   |
| `-x`, `!x`             | `neg()`, `not()`                          |
| `x[i]`, `x[a:b]`       | `get(i)`, `slice(lo: int?, hi: int?)` (a bound that is left out is `null`) |
| `e in x`, `e !in x`    | `x.contains(e): bool`                     |

A plain `fun` with one of these names is an ordinary method; only `op fun` makes it an operator.

---

← [Expressions](expressions.md) · [Language reference](README.md) · Next: [Traits](traits.md) →
