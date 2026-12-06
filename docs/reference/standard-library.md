[Forge documentation](../README.md) › [Language reference](README.md) › The standard library

# The standard library

The standard library, [std.forge](../../src/main/resources/forge/std.forge), is bundled with the compiler and part of
every program, much like Kotlin's `kotlin` package. You don't import it (`import "std"` is allowed but changes
nothing). It is worth opening the file itself: it is ordinary Forge, every declaration has a documentation comment,
and editors take you there when you go to the declaration of `map` or `fold`.

Its `ext fun`s are implemented by the runtime of every target. The rest is Forge code, which a generated compiler
contains only if it uses it, even without `-opt`. A function or `val` that the program declares with the same
receiver and name, or with the same name for `char` and `fail`, takes precedence over the one in the standard
library.

## Functions and properties

| Of        | Functions and properties                                                                                       |
|-----------|-------------------------------------------------------------------------------------------------------|
| `int`, `long`, `float`, `bool` | `str()`: as text (floats like Kotlin's `Float.toString`)                        |
| `int`, `long`, `float` | `max(other)`, `min(other)`, `compareTo(other)`; `int.abs()`, `long.abs()`                |
| `str`     | `str()` (itself), `compareTo(other)` (by the codes of the characters), `size`, `toInt()`, `toLong()`, `toFloat()` (fail unless the whole text is a number), `doubleBits()` (the IEEE 754 bits of the 64-bit double the text is, as a `long`, e.g. for class files), `indexOf(t)` (-1 if absent), `startsWith(t)`, `endsWith(t)`, `replace(a, b)`, `upper()`, `lower()`, `trim()`, `split(separator)`, `code(i)`, `utf8()` (the bytes), `unescape()` (`\n \t \r \0`; `\x` is x) |
| `List<T>` | `size`, `indexOf(x)`, `reversed()`, `toSet()`; `List<str>.join(separator)`; `union(other)`: the elements, then those of `other` not in it (no duplicates); `minus(other)`, also `xs - ys`; `distinct()` (first occurrences, in order); `disjoint(other)` |
| `List<T>`, with functions | `map(f)`, `filter(p)`, `flatMap(f)`, `fold(init, f)`, `any(p)`, `all(p)`, `count(p)`, `find(p)` (`null` if none), `groupBy(key)`, `sortedWith(compare)`, `sortedBy(key)` (a `Comparable` key), `maxBy(key)`, `minBy(key)`, `joinWith(separator, f)`; `sorted()` of `Comparable` elements (all sorts are stable) |
| `List<T>`, with tuples | `withIndex()`: `[(0, a), (1, b)]`; `zip(other)`: `[(a, x), (b, y)]`                       |
| `List<int>`, `List<long>`, `List<float>` | `sum()`; `max()`, `min()` of ints and floats (fail for an empty list)   |
| `Set<T>`  | `size`, `toList()`, `remove(x)`, `map(f)` (a list), `fold(init, f)` (in the order the elements were added) |
| `Map<K, V>` | `size`, `keys()`, `values()` (lists, in the order of the map), `remove(key)`, `entries()` (`(key, value)` tuples), `mapValues(f)` |
| graphs    | `graphOf(entry, edges)`, `spanOf(node)`, `childrenOf(node)`, and the methods of `Graph`; see [Graphs and flows](graphs.md) |
| diagnostics | the module `diag`: `Diagnostic`, `Severity`, `Fix`, `Edit`, `diagnosticsOf`, `format`; see [Diagnostics](diagnostics.md) |

## Functions without a receiver

`fail(message)` stops the program with an error: a `ForgeError`, an `IllegalStateException` in Kotlin, a panic in
Rust. Its type is `Nothing`, so it fits wherever a value is expected, as in `x ?: fail("missing")` or
`if b == 0 then fail("division by zero") else a / b`.

`TODO(msg)` stops with `todo: msg`. It is meant for what is not written yet, and the quick fixes of the IDE generate it
as the body of new declarations. Editors color it like a TODO comment.

`char(code)` is the character with the given code, as a `str`.

## Traits

`Comparable` requires `op fun compareTo(other: Self): int` and is satisfied by `int`, `long`, `float` and `str`, so
`"a" < "b"` works as well. `Printable` requires `str(): str` and is satisfied by `int`, `long`, `float`, `bool` and
`str`. See [Traits](traits.md).

## How the collection functions work

`map` and `fold` are themselves written in Forge, as recursive functions that halve the list, so the depth of the
recursion is the logarithm of the list's size. The other functions on lists are built from them. A program can write
its own the same way: functions may call themselves, and only attributes and constants must not depend on themselves.

## What belongs to the language

The operators and the types that the runtimes define, `Graph`, `Edge`, `Vertex`, `Span`, and `ParseError` and
`ParseResult` (see [Error recovery](parsers.md#error-recovery)), are part of the language rather than of std.forge. Their functions are declared in std.forge like all the others (`ext fun graphOf(...)`,
`ext fun spanOf(...)`, `ext fun Graph.succ(...)`), so that every function has a declaration in Forge that editors can
show and go to.

---

← [Diagnostics](diagnostics.md) · [Language reference](README.md) · Next: [The command line compiler](../tools/command-line.md) →
