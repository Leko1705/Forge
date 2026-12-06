[Forge documentation](../README.md) › [Language reference](README.md) › Expressions

# Expressions

Everything that computes a value in Forge is an expression: the bodies of functions, the equations of attributes,
the producers of parser rules. There are no statements, no assignments and no loops. Lists and sets are gone through
with `map`, `fold` and the other functions of the [standard library](standard-library.md), for example
`xs.map { it * 2 }` or `xs.fold(0) { acc, x -> acc + x }`, and functions may be recursive.

## Operators

The arithmetic operators are `+ - * / %` and unary `-`, and on integers there are the shifts `<<`, `>>` (which keeps
the sign) and `>>>`. `+` on two strings concatenates them, and `++` concatenates lists, sets and maps. Comparisons are
`== != < > <= >=`, and the logical operators `&& || !` evaluate their right side only when needed.
`x in xs` and `x !in xs` test for membership, as described under [Types](types.md#collections). `v is T` tests
whether a value is of a type, and `v as T` converts between numeric types or treats a node as a more specific type.
A node can also be tested for, and treated as, an interface that its own type does not implement, if some node
implements both: `s is Def` for an `s: Stmt` when `for Function impl Stmt` makes a `Function` both.

The operators bind as in Kotlin, from the tightest to the loosest:

| Operators                                          | Example                                  |
|----------------------------------------------------|------------------------------------------|
| postfix: `.`, `?.`, calls, `[i]`, `!!`             | `a + b!!.c` is `a + ((b!!).c)`           |
| prefix: `-`, `!`                                   | `-x!!` is `-(x!!)`                       |
| `as`                                               | `a + b as T` is `a + (b as T)`           |
| `* / %`, then `+ -`, then `<< >> >>>`, then `++`   |                                          |
| `< > <= >=`, then `in !in`, then `is`              | `a \|\| b is T` is `a \|\| (b is T)`     |
| `== !=`, then `&`, `\|`, `&&`, `^`, `\|\|`            |                                          |
| `?:`, then `where`, then `if`                      |                                          |

An operator can be given a meaning for a type that has none with an [operator function](functions.md#operator-functions),
`op fun Vec.plus(o: Vec): Vec`.

## if

`if c then a else b` is an expression, and both branches are required. Its type is the common type of the two
branches. An empty list, set or map in one branch takes its type from the other one, so `if c then [] else [1]` is a
`List<int>` also where no type is expected, as in a `where`; the same holds for the cases of a `match`.

## match

`match` compares a value with a list of patterns and evaluates the expression of the first one that matches:

```
fun Type.repr(): str = match this {
    Type.INT -> "int"
    Type.ERROR(msg) -> "error: " + msg
    _ -> "other"
}
```

A pattern is an enum item with patterns for its fields (`Type.ERROR(msg)`, `Type.ERROR(_)`), a tuple (`(0, s)`), a
list of a fixed length (`[a, b]`), a list split into its first element and the rest (`head :: tail`), or a value
such as `0`, `"+"`, `true`, `null`, a constant or a parameter. Inside enum items, tuples and lists, a name is a
variable that matches anything and names it, and `_` matches anything without naming it. A whole pattern that is a
new name, one that is not a constant, parameter or other value in scope, also matches anything and names the value:
`n if n < 0 -> "negative"  n -> "positive"`. A case can have a guard,
`Type.ERROR(m) if m == "" -> ...`, and then it only matches if the guard is true. `_ -> ...` as the last case
matches everything the cases before it did not.

The cases of a `match` are checked as in Rust and OCaml. Each case must be reachable: if the cases before it already
match all of its values, it is an error. Together the cases must match every possible value, and if they don't, the
error names one that is missing, for example
`'match' does not cover all values: '(Type.Integer, Type.Integer)' is not matched`. Enum items, tuples, lists, `true`
and `false` and `null` are taken apart for this check. Numbers and strings have too many values to list, so a match on
them needs `_`, and a case with a guard covers nothing, since whether the guard holds is only known when the program
runs.

## Local bindings: where

`e where x = 1, y: int = x + 1` names values for the expression `e`. A binding may have a type; without one, its type
is that of its value. The bindings can refer to each other in any order. Their values are computed once, in the order
their dependencies require, and a binding that depends on itself is an error. A tuple can be taken apart:
`where (name, age) = person`.

```
fun area(d: int): int = r * r * 3 where r = d / 2
fun norm(v: Vec): int = x + y where x = v.x.abs(), y = v.y.abs()
fun swap(t: (int, str)): (str, int) = (b, a) where (a, b) = t
```

A `where` applies to the whole expression before it, including a whole `if ... else` that it ends, so
`if c then x else x + 1 where x = f()` sees `x` in both branches. `a where x = 1 where y = 2` is the same as
`a where x = 1, y = 2`. In parentheses, a `where` only applies to what is inside them.

## Strings with expressions

`"total: ${a + b}!"` puts the values of expressions into a string. Strings are inserted as they are and other values
with their `str()` method, which `int`, `long`, `float` and `bool` have and which any type can declare,
`fun Money.str(): str = ...`. A value without one, like a list or an optional value, is an error. The expressions can
contain strings themselves, `"${names.join(", ")}"`, and a name alone needs no braces: `"$name has $n"`. `\$` is a
literal dollar sign, so `"\${x}"` and `"\$x"` are the texts `${x}` and `$x`. The escapes `\n`, `\t`, `\r`, `\"` and
`\\` work as usual.

## Null safety

A value of an optional type, `T?`, may be `null`, and Forge makes sure it is checked before it is used. The tools are
those of Kotlin.

A *safe call* `x?.name` or `x?.f(y)` is `null` if `x` is, and otherwise the member of `x`; its type is that of the
member made optional. As in Kotlin, a safe call does not cover the rest of a chain, so `x?.a.b` needs `?.` before `b`
too, `x?.a?.b`.

The *elvis operator* `a ?: b` is `a` if it is not `null`, and `b` otherwise. `b` is often a default value or a call
of `fail`.

The *not-null assertion* `x!!` is `x` as a `T`, and stops the program with an error if `x` is `null`.

A *smart cast* makes these unnecessary in many places. Where a condition shows that a value is not `null`, it has its
type without `?`:

```
fun inc(x: int?): int = if x != null then x + 1 else 0
fun small(x: int?): bool = x == null || x < 3
fun hasNext(r: Node?): bool = r != null && r.next != null
```

This works for parameters, local bindings and fields of `this`, such as `this.returned`, in the branches of `if`
and on the right of `&&` and `||`.

Forge warns about checks that can never fail: `?.`, `?:` or `!!` on a value that is never `null`, a comparison with
`null` that is always true or always false, and a `?` in a declared type when none of the values is ever `null`.
The [IntelliJ plugin](../tools/intellij.md) has quick fixes that remove them.

## Lambdas and calls

Calls look as in most languages, `f(x, y)` and `x.method(y)`. Lambdas are written in braces, `{ x -> x + 1 }`, and a
lambda as the last argument can follow the call, `xs.map { it * 2 }`. These are described in
[Functions and lambdas](functions.md).

---

← [Types](types.md) · [Language reference](README.md) · Next: [Functions and lambdas](functions.md) →
