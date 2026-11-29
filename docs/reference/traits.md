[Forge documentation](../README.md) › [Language reference](README.md) › Traits

# Traits

A type parameter can have bounds, `fun <T: Named & Sized>`, which say what the type must offer, so that the function
can use it. A bound is either a trait or a type.

## Declaring and satisfying traits

A trait names the members a type must have. Inside it, `Self` stands for the type itself:

```
trait Named { fun name(): str }
trait Sized { val weight: int }

record Dog { label: str }
fun Dog.name(): str = "dog " + this.label
val Dog.weight: int = this.label.size

fun <T: Named & Sized> heaviest(xs: List<T>): str = xs.fold(xs[0]) { acc, x -> if x.weight > acc.weight then x else acc }.name()
fun <T: Comparable> largest(a: T, b: T): T = if a > b then a else b      // `<` and `>` are the op fun compareTo of Comparable
```

A type has a trait if it has its members, as methods, `op fun`s or `val`s of its own or of the standard library. It
never declares that it has it; `Dog` above is `Named` and `Sized` simply because the two members exist.

A member that is an `op fun` is an operator on values of the type parameter, and a type needs an `op fun` to provide
it; a plain `fun` of the same name is not an operator. A member that is a plain `fun` can be satisfied by any method
of that name, including an `op fun`. Because traits declare their operators themselves, two traits can have
operators with different signatures:

```
trait Indexed { op fun get(index: int): str }        // x[0] is a str
trait Keyed { op fun get(key: str): int }            // x["a"] is an int
fun <T: Indexed> initial(x: T): str = x[0]
```

A `val` member can also be satisfied by what is read like a field: a field of a record or a node, or an attribute
(`syn`, `circular` or `coll`, including an abstract `syn` of a node interface) if its type fits. Inherited attributes
do not count, because they can only be read on `this`.

```
trait Totaled { val total: int }
syn Expr.total: int                        // abstract: each node has its own equation
fun <T: Totaled> sum(xs: List<T>): int = xs.fold(0) { acc, x -> acc + x.total }
sum([Add(Num(1), Num(2)) as Expr, Num(4)])  // 7: the attribute, cached as always
```

The rules of operator functions apply to `op fun` members too: the name of an operator, its number of parameters, an
`int` from `compareTo` and a `bool` from `contains`. So `largest(3, 8)`, `largest("pear", "apple")` and
`largest(Money(150), Money(99))` (given an `op fun Money.compareTo(other: Money): int`) all work, while
`largest([1], [2])` is an error that names the missing `op fun List<int>.compareTo(other: List<int>): int`.

Inside a generic function, the members of its traits can be used on values of the type parameter, also through
operators (`a < b` with `compareTo`) and in strings (`"${x}"` with `str()`). A generic function that calls another
passes its bounds on, and must have them itself.

The standard library declares two traits: `Comparable`, with `op fun compareTo(other: Self): int`, which `int`,
`long`, `float` and `str` have, and `Printable`, with `str(): str`, which `int`, `long`, `float`, `bool` and `str`
have. Functions such as `sorted` use them: `fun <T: Comparable> List<T>.sorted()`.

## How it works

A function receives the members of the traits of its type parameters as hidden parameters, often called witnesses.
`largest(3, 8)` passes `int.compareTo` along with the two numbers. That is why traits work the same in every target
language, without virtual dispatch and without the types declaring anything.

## Types as bounds

A type as a bound, `fun <T: Expr>`, makes the members of that type, its fields, attributes and methods, members of
`T`, and a `T` is then an `Expr`:

```
fun <T: Expr> sum(xs: List<T>): int = xs.fold(0) { acc, x -> acc + x.value }
```

## Traits as parameter types

A trait can be the type of a parameter, as a short way to write a type parameter that is used once:

```
fun show(x: Printable): str = "<${x.str()}>"           // is fun <T: Printable> show(x: T): str
fun both(a: Printable, b: Printable): str = ...         // two type parameters: both(1, "a") works
fun names(xs: List<Named>): str = ...                   // a list of one type that is Named
```

Each such parameter has a type parameter of its own. Parameters that must have the same type, and results of that
type, need the written form, `fun <T: Comparable> largest(a: T, b: T): T`. A trait is not a type anywhere else: not
the type of a result, a field or a local binding.

---

← [Functions and lambdas](functions.md) · [Language reference](README.md) · Next: [Files and modules](modules.md) →
