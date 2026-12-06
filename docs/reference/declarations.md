[Forge documentation](../README.md) › [Language reference](README.md) › Declarations

# Declarations

This page describes the declarations that make up the data and the functions of a program: nodes, records, enums,
functions, properties and constants. Attributes, graphs and parsers have pages of their own.

```
node Program(decls: List<Decl>)          // a node with children and fields
node Decl                                // an interface node (no parameter list)
node Function(name: str, body: Expr): Decl
for Function impl Named                  // more interfaces

enum Type { INT, STR, ERROR(msg: str) }
record Diagnostic { msg: str, line: int }
fun Type.repr(): str = match this { Type.INT -> "int"  Type.STR -> "str"  Type.ERROR(m) -> m }
ext fun str.int(): int                   // implemented in the target language
val Type.isError: bool = match this { Type.ERROR(_) -> true  _ -> false }   // a property: t.isError
const greeting = "hello"                 // a constant, with an inferred type
const limit: int = 2 * width             // or a declared one; constants may use each other in any order
```

## Nodes

Nodes are the syntax tree, and the only kind of value that attributes are computed on. A node declared with a
parameter list, `node Function(name: str, body: Expr)`, is a *concrete* node: it can be created by calling it like a
function, `Function("main", body)`, and its parameters are its fields, read as `f.name` or, in an equation, as
`this.name`. A node with an empty parameter list, `node Skip()`, is concrete too.

A node declared without a parameter list, `node Decl`, is an *interface node*. It cannot be created; it is a type that
other nodes implement, and attributes declared on it apply to all of them. A node implements one interface after the
colon of its declaration, `node Function(...): Decl`, and any number of further ones with `for Function impl Named`.
An interface node can itself implement another interface, `node Stmt: Vertex`. Every node implements the builtin
interface `Vertex`, which is what the [graphs](graphs.md) are made of.

Fields whose type is a node, an optional node or a list of (optional) nodes, also an optional list such as
`args: List<Expr>?`, are the *children* of the node. Constructing a node
makes it the parent of its children, and the inherited attributes of a child are given by its parent. A node has one
parent: a node that already has one and becomes the child of another node is copied, the whole tree below it with it,
so that the original stays where it was. Fields of any other type are plain values.

Nodes cannot have type parameters, and their fields cannot be changed after the node is made. In the generated code a
concrete node is a class and an interface node an interface.

`node N(...): I by tree` declares a node that *forwards* to another tree. This is described with the
[attributes](attributes.md#forwarding).

## Records

A record is a value with named fields, `record Diagnostic { msg: str, line: int }`. It is created by calling it with
its fields in order, `Diagnostic("unknown name", 3)`, and its fields are read like those of a node,
`d.msg`. Records are values in the full sense: they are immutable, and two records are equal if their fields are
equal. Unlike nodes, they have no parent and no attributes, and they can be generic, `record Pair<A, B> { first: A,
second: B }`, as described under [Types](types.md#generic-records-and-enums).

## Enums

An enum is a type with a fixed set of values, its *items*: `enum Type { INT, STR, ERROR(msg: str) }`. An item without
parameters is a single value, written `Type.INT`. An item with parameters, `ERROR(msg: str)`, is a family of values,
made like a record, `Type.ERROR("mismatch")`, and taken apart by a [`match`](expressions.md#match):
`match t { Type.ERROR(m) -> m  _ -> "" }`. Enums can be generic too: `enum Option<T> { NONE, SOME(value: T) }`.

## Functions and methods

`fun twice(x: int): int = x * 2` declares a function. The parameters and the result have declared types, and the body
is a single expression. There are no statements in Forge, so a longer function is a longer expression, usually with
`if`, `match` and [`where`](expressions.md#local-bindings-where). Functions may call themselves and each other
recursively.

A function with a receiver type before its name is a *method* of that type: `fun Type.repr(): str` is called as
`t.repr()`, and inside its body `this` is the receiver. Any type can be a receiver, including builtin types
(`fun str.shout(): str = this.upper() + "!"`) and generic ones (`fun <T> List<T>.second(): T?`). A method declared by
the program comes before one of the same name in the [standard library](standard-library.md).

Functions can be generic, can be passed around as values, and can define operators. These are described in
[Functions and lambdas](functions.md).

## Properties

`val Type.isError: bool = ...` declares a *property*: a method without parameters that is read like a field,
`t.isError`. It is computed again at every use. Properties are for records, enums and builtin types
(`val <T> List<T>.last: T? = ...`). Nodes have synthesized attributes instead, which look the same at the place of use
but are cached.

## Constants

`const greeting = "hello"` declares a constant. Its type can be written, `const limit: int = 2 * width`, or it is
that of its value. Constants are inlined: every use of a constant is replaced by its value, so the generated code has
no variable for it. Their values can use other constants, in any order, but not `this` or local variables, and a
constant whose value depends on itself is an error.

## External declarations

`ext fun str.int(): int` declares a function without a body. It is implemented in the target language, by the
program that uses the generated code, and how that is done differs per target: an extension function in the same
package for Kotlin, a static method of `NameExternals` for Java, a function in `name_externals.py` for Python, and so
on (see [Targets](../tools/targets.md)). An `ext val` declares an external property, implemented like an `ext fun`
without parameters. The standard library itself declares the functions that every runtime implements in this way.

## Names in the generated code

Functions keep their names in the generated code, and methods are named after their receiver: `fun Type.repr()` is
`Type_repr` (and `f_Type_repr` in OCaml), an `ext fun int.text()` is `int_text`. A name that is a keyword of the target
language gets a `_` appended. Names starting with `__` are reserved for the runtime.

---

← [Language reference](README.md) · Next: [Types](types.md) →
