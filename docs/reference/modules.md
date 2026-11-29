[Forge documentation](../README.md) › [Language reference](README.md) › Files and modules

# Files and modules

## Imports

A program can be spread over several files. `import "jvm.forge"` at the top of a file makes the declarations of the
imported file part of the program, as if they were written in the importing file, and the whole program is compiled
into one output file. The path is relative to the importing file. A file imported more than once, directly or
through other imports, is included once.

The [standard library](standard-library.md) is part of every program without an import. `import "std"` is allowed
but changes nothing.

With `-opt`, the [compiler](../tools/command-line.md) keeps everything the compiled file declares, but of the
imported files only what is used. A library like a code generator backend can therefore be imported without growing
every program that uses a small part of it.

## Modules

`mod name { ... }` groups declarations under a name. Outside of the module they are written `name::Decl`. Modules can
be nested, as in `geometry::shapes::area`, and inside a module the names of the enclosing modules are visible.

`use geometry` makes the declarations of a module usable by their plain names, and `use geometry::shapes::Shape` makes
just one of them usable. A `use` at the top level of a file applies to that file, one inside a module to that
module. A name that two modules brought in with `use` both declare is ambiguous and needs to be written with its
module.

```
mod geometry {
    record Point { x: int, y: int }
    fun origin(): Point = Point(0, 0)
    mod shapes {
        enum Shape { CIRCLE(r: int), RECT(w: int, h: int) }
        fun area(s: Shape): int = match s { Shape.CIRCLE(r) -> 3 * r * r  Shape.RECT(w, h) -> w * h }
        fun corner(): Point = Point(1, 1)          // Point of the enclosing module
    }
}
mod catalog { record Item { code: int } }
mod inventory { record Item { name: str } }       // another Item
use geometry::shapes

fun f(): int = geometry::origin().x + area(Shape.RECT(2, 3)) + catalog::Item(7).code
```

Modules name types, functions, constants, parsers, graphs and traits. Members are found through their owner and need
no module: fields, attributes, methods and the rules of parsers. `fun Point.plus(...)` in a module is a method of
`Point` everywhere. Inherited attributes and ports have global names.

A qualified name is written without spaces, `geometry::Point`. (`head :: tail` in a list pattern has them.) In the
generated code, `geometry::Point` becomes `geometry__Point`, so names in modules may not contain `__`. A Kotlin
program can import such a name under a shorter one: `import kiln.jvm__ClassFile as ClassFile`.

The [Kiln](../examples/kiln.md) example uses both mechanisms: its JVM backend is a separate file with all of its
declarations in `mod jvm { ... }`, and the front end starts with `import "jvm.forge"` and `use jvm`.

---

← [Traits](traits.md) · [Language reference](README.md) · Next: [Attributes](attributes.md) →
