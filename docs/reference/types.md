[Forge documentation](../README.md) › [Language reference](README.md) › Types

# Types

Forge is statically typed. Parameters, results, fields and attributes have declared types, and the types of
expressions and local bindings are inferred.

## Builtin types

`int` is a 32-bit integer and `long` a 64-bit one, `float` a 32-bit floating point number, `bool` is `true` or
`false`, and `str` a string. Arithmetic wraps around on overflow, as on the JVM, in every target.

A `long` literal is written with an `L`, `1L`, and an int literal where a long is expected is one, so
`val x: long = 1` works. Arithmetic on an `int` and a `long` is done on longs, and with a `float` on floats. `as`
converts between the numeric types: `x as int` keeps the low 32 bits of a long, and `2.5 as long` is 2.

Strings are UTF-16 in Kotlin, Java and JavaScript, code points in Python, and UTF-8 bytes in C++, Rust and OCaml.
Sizes, indexes and the functions `code`, `upper`, `lower` and `trim` agree between targets for ASCII text.

## Collections

`List<T>`, `Set<T>` and `Map<K, V>` are immutable collections. A set contains no element twice and keeps the order in
which elements were added, and so does a map for its keys. `++` combines two collections of the same kind.

| Literal or access     | Meaning                                                                                 |
|-----------------------|-----------------------------------------------------------------------------------------|
| `[1, 2]`, `[0:n]`     | a list; the ints `0` to `n - 1`                                                         |
| `{1, 2}`, `{}`        | a set; the empty set                                                                    |
| `{"a": 1}`, `{:}`     | a map; the empty map                                                                    |
| `xs[i]`, `s[i]`       | an element, a character of a `str`; below 0 counts from the end (`xs[-1]` is the last)  |
| `xs[a:b]`, `s[a:b]`   | elements (characters) `a` to `b - 1`; a bound may be left out (`xs[1:]`), below 0 counts from the end, and bounds out of range are clamped |
| `x in xs`             | whether `x` is an element of a list or set, a key of a map, or part of a `str`          |

The element type of a list literal is inferred from its elements. A list of different nodes has their most specific
common interface as its element type, so `[Push(1), Label("end")]` is a `List<Insn>` if both are `Insn`s. An empty
list takes its type from where it is used, which is why `[]` can be the initial value of a `List<str>`.

## Optional types

`T?` is a `T` or `null`. A value of an optional type has to be checked before it is used as a `T`, and Forge offers
the same tools for that as Kotlin: safe calls `x?.name`, the elvis operator `x ?: default`, the assertion `x!!`, and
smart casts after a check such as `if x != null then ...`. They are described under
[Expressions](expressions.md#null-safety).

## Function types

`(int, str) -> bool` is the type of a function that takes an `int` and a `str` and returns a `bool`; `() -> int`
takes nothing. See [Functions and lambdas](functions.md#functions-as-values).

## Nothing

`Nothing` is the type of an expression that never produces a value, such as a call of `fail`, which stops the program
with an error. A value of type `Nothing` fits wherever any type is expected, so `x ?: fail("missing")` is of the type
of `x`, and `if b == 0 then fail("division by zero") else a / b` is an `int`. A function can be declared to return
`Nothing`, and then its body must be of type `Nothing` too:

```
fun impossible(what: str): Nothing = fail("impossible: " + what)
fun checked(n: int): int = if n >= 0 then n else impossible("negative")
fun wrong(): Nothing = 1      // error: expected type 'Nothing' but got int
```

## Tuples

A tuple groups a fixed number of values of possibly different types: `(1, "a")` has the type `(int, str)`. Its
elements are `t.0`, `t.1` and so on, and `t.1.0` for nested ones. Tuples are equal if their elements are, they can be
keys of maps, and they are taken apart by patterns, `match t { (0, s) -> s  (n, _) -> ... }`, and by
`where (a, b) = t`.

## Generic records and enums

Records and enums can have type parameters. They are inferred where a value is made, from its fields and from the
type expected there.

```
record Pair<A, B> { first: A, second: B }
enum Option<T> { NONE, SOME(value: T) }
enum Result<T, E> { OK(value: T), ERR(error: E) }

fun <A, B> Pair<A, B>.swap(): Pair<B, A> = Pair(this.second, this.first)
fun <T> Option<T>.orElse(other: T): T = match this { Option.SOME(v) -> v  _ -> other }
fun parse(s: str): Result<int, str> = if s == "" then Result.ERR("empty") else Result.OK(s.size)
```

A type parameter that nothing binds is `Nothing`: `Option.NONE` is an `Option<Nothing>`. Since generic records and
enums are covariant (their values are immutable), an `Option<Nothing>` is also an `Option<int>`, and `Option.NONE`
can be used wherever any `Option` is expected. Nodes cannot be generic, because they are the tree that attributes are
computed on.

## Graph types

`Vertex`, `Graph`, `Edge` and `Span` are defined by the runtime. They are described in [Graphs and flows](graphs.md)
and, for `Span`, the position of a node in the source, under [Parsers](parsers.md#positions).

---

← [Declarations](declarations.md) · [Language reference](README.md) · Next: [Expressions](expressions.md) →
