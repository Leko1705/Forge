[Forge documentation](../README.md) › Targets and generated code

# Targets and generated code

Forge generates one file per program, containing the whole compiler together with a small runtime. The file needs
nothing but the standard library of its language. All targets compute the same results. The repository checks this
by running a conformance program that uses every feature of Forge, and the [Kiln](../examples/kiln.md) compiler, in
each of them and comparing what they produce.

## Kotlin

Kotlin is the default target. The output is one file for the JVM. Nodes become classes, and constructing a node sets
the parent of its children. Interface nodes become interfaces, enums sealed classes, records data classes, and
attributes properties of the node classes. Graph definitions become `__FlowGraph` values, and parsers objects with one
function per rule. Names that start with `__` are reserved for the runtime.

External functions (`ext fun`) are extension functions that the program defines in the same package, so
`ext fun int.text(): str` is implemented as `fun Int.text(): String`.

The generated code names Kotlin's own types by their full names (`kotlin.String`), so nodes, records and enums may be
called `String`, `Int` or `Array`. Hand written code in the same package sees the declarations of the package first,
though: there `String` means the node. Import the Kotlin type by name, `import kotlin.String`, in the files of the
package that need it, or put the generated code in a package of its own.

## The other targets

| Target   | File                     | Values                                                         | External functions                                |
|----------|--------------------------|----------------------------------------------------------------|---------------------------------------------------|
| `kotlin` | `name.kt`                | Kotlin classes, `Int`, `String`, `List`, ...                   | extension functions in the same package           |
| `java`   | `Name.java` (one class)  | nested classes with typed fields and attribute accessors (`num.type()`); `Integer`, `String`, `java.util.List<Object>`, ... | static methods of `NameExternals`: `public static String int_text(Integer self)` |
| `python` | `name.py`                | classes with attributes as properties (`num.type`); `int`, `str`, `list`, `dict`, ... | functions in `name_externals.py`: `def int_text(self)` |
| `cpp`    | `name.hpp` (C++17)       | `rt::V`: `rt::I(1)`, `rt::S("x")`, `rt::L({...})`; attributes are functions: `attr_type(node)` | functions declared in the namespace and defined by the program: `rt::V name::int_text(rt::V self)` |
| `rust`   | `name.rs` (a module)     | `rt::V`: `V::Int(1)`, `rt::s("x")`, `rt::list(vec![...])`; attributes are functions | functions of the sibling module `name_externals`: `pub fn int_text(this: V) -> V` |
| `ocaml`  | `name.ml` (OCaml 4.14+)  | `Rt.v`: `Int 1`, `Str "x"`, `List [| ... |]`; attributes are functions | references to set: `Name.ext_int_text := (fun v -> ...)` |
| `javascript` | `name.js` (an ES module, ES2020) | classes with attributes as getters (`num.type`); numbers, strings, arrays, and maps and sets of the runtime that compare keys by value | exported functions of `name_externals.js`: `export function int_text(self)` |

Functions keep their names, and methods are named after their receiver: `fun Type.repr()` is `Type_repr`
(`f_Type_repr` in OCaml), and an `ext fun int.text()` is `int_text`. Names that are keywords of the target get a `_`
appended.

A parser rule `P.rule` is called as `P.rule(source)` in Kotlin, Java, Python and JavaScript, and as
`parse_P_rule(input)` in the other targets. A failed parse throws a `ParseException` (`rt::ParseException` in C++,
`Rt.Parse_error` in OCaml). In Rust it panics with an `rt::ParseError`, which `rt::catch_parse(|| ...)` turns into an
`Err`.

`P.ruleWithErrors(source)` (`parse_P_ruleWithErrors(input)`) parses with [error recovery](../reference/parsers.md#error-recovery)
and never throws for a syntax error. It returns a `ParseResult` with `value` and `errors`, a list of `ParseError`s
with `message`, `span` and `expected`: classes of these names in Kotlin, Java, Python and JavaScript, and records
(`rt::field(result, 0)` for the value) in C++, Rust and OCaml, like `Span`. In Rust, the Forge record `ParseError` is
a value; the `rt::ParseError` of a failed `parse_P_rule` is the type of the panic.

Attribute evaluation recurses deeply on large trees. The C++ and Rust runtimes have `rt::with_stack(megabytes, f)` to
run a function on a thread with a large stack, and on the JVM the stack size is set with `-Xss`.

Regular expressions in parsers have Java's syntax in every target. The C++, Rust and OCaml targets compile them at
generation time into a program for a small backtracking matcher in their runtime. That matcher supports all of Java's
syntax except lookbehind, Unicode classes and flags, and it matches the bytes of UTF-8 text. The JavaScript target
translates them into JavaScript's syntax, so that `\s`, `.`, `$`, `\Q...\E`, `\p{Alpha}` and the other POSIX classes,
`\h`, `\R` and a leading `(?i)` mean what they mean in Java. Possessive quantifiers and atomic groups are matched like
greedy ones there.

## JavaScript: compilers for the web

`-t javascript` generates one ES module without dependencies, so the generated compiler runs in the browser as well
as in Node.js:

```html
<script type="module">
    import { Calc, attr_type } from "./calc.js";
    const program = Calc.program(source, "input.calc");   // throws a ParseException with line and column
    console.log(program.type);                              // attributes are getters (or attr_type(program))
</script>
```

Everything the program declares is exported: node, record and enum classes (`new Num(1)`, `Type.INT`,
`new Type.ERROR("x")`), interface nodes for `instanceof` (`x instanceof Expr`), functions, parsers, graphs,
`attr_<name>`, `inh_<name>` and `coll_<name>`, and also `ForgeError`, `ParseException`, `ParseError`, `ParseResult`,
`Graph`, `Edge`, `Span`, `Vertex`, `graphOf` and `spanOf`.

An `int` is a number that wraps at 32 bits as on the JVM, a `float` a number rounded to 32 bits with `Math.fround`, and
a `long` a `BigInt`. `null` is `null`, and lists are arrays. Binary parsers take an array of ints, a `Uint8Array` or an
`ArrayBuffer`.

Browsers load modules over HTTP and not from `file://` URLs, so serve the directory, for example with
`python3 -m http.server`. In Node.js, put `{ "type": "module" }` in a `package.json` next to the file, or rename it to
`.mjs`. The depth of recursion is limited by the engine, and very deep trees can exceed the stack of a browser; Node.js
takes `node --stack-size=...`.

[examples/kiln/javascript](../../examples/kiln/javascript) has a page that compiles Kiln to class files in the
browser (`index.html`) and a command line driver for Node.js (`kilnc.js`).

---

← [The command line compiler](command-line.md) · [Forge documentation](../README.md) · Next: [The IntelliJ plugin](intellij.md) →
