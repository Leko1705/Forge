[Forge documentation](../README.md) › Examples › Kiln

# Kiln: a language compiled to JVM class files

Kiln is a small imperative language whose compiler is written entirely in Forge. It shows how the parts of Forge
work together in a compiler of realistic size. The compiler is two files in
[examples/kiln](../../examples/kiln): [kiln.forge](../../examples/kiln/kiln.forge) defines the language, and
[jvm.forge](../../examples/kiln/jvm.forge) is a JVM backend that any Forge language can use. Kiln programs compile to
`.class` files that `java` runs.

```
fun fib(n: int): int {
    if n < 2 {
        return n
    }
    return fib(n - 1) + fib(n - 2)
}

fun main() {
    var i = 0
    while i <= 15 {
        print("fib(" + i + ") = " + fib(i))
        i = i + 1
    }
}
```

In the Forge repository, compile this program, [programs/fib.kiln](../../examples/kiln/programs/fib.kiln), and run it:

```bash
./gradlew kilnc --args="examples/kiln/programs/fib.kiln -d build/kiln"
java -cp build/kiln Fib
```

## The language

Kiln has the types `int`, `bool` and `str`, and functions with parameters and an optional return type; `main()` is
where a program starts. Its statements are variable declarations `var x = e`, assignments `x = e`,
`if c { } else if c { } else { }`, `while c { }`, `break`, `return e`, `print(e)`, calls, and blocks `{ }`, which have
a scope of their own. Expressions have the arithmetic operators `+ - * / %`, the comparisons `< <= > >= == !=`, the
short-circuit operators `&&` and `||`, unary `-` and `!`, calls and literals. `+` concatenates when one of its operands
is a `str`, and `==` compares strings by content.

The compiler reports unknown names, type errors, wrong arguments, a `break` outside a loop, a missing `return`,
functions declared twice and a missing `main`. It warns about unreachable code and about values that are never
read.

## How it works

```
source ──Kiln parser──▶ Kiln tree ──attributes──▶ diagnostics
                                  └──syn code──▶ JVM IR tree (jvm.forge) ──attributes──▶ class file bytes
```

`kiln.forge` starts with `import "jvm.forge"` and `use jvm`, so the two files are one program, and Kiln uses the
declarations of the module `jvm` (all of jvm.forge is inside `mod jvm { ... }`) by their plain names. The function
`compile(name, source)` wraps the parsed program in a `Module` node, and `Module.compiled` returns the diagnostics and,
if there are no errors, the bytes of the class file.

### jvm.forge: the backend

The backend's intermediate representation is a tree: `JClass(name, superName, methods)`,
`JMethod(access, name, descriptor, maxLocals, code)`, and instructions such as `JOp`, `JPush`, `JLdc`, `JLoad`,
`JStore`, `JJump`, `JLabel`, `JGetStatic` and `JInvoke`. A front end builds this tree and reads `JClass.bytes`.
Everything in between, the whole translation to bytes, is attributes:

| What                          | How                                                                                     |
|-------------------------------|-----------------------------------------------------------------------------------------|
| constant pool                 | `coll JClass.constants`: every instruction contributes the constants it needs; `JClass.pool` adds their dependencies and removes duplicates, `JClass.index` numbers them |
| instruction sizes and bytes   | `syn JInsn.size`, `syn JInsn.bytes`, per instruction kind; `JPush` picks `iconst`, `bipush`, `sipush` or `ldc_w` |
| offsets and jumps             | `syn JMethod.offsets` (a fold), `syn JMethod.labels`; `JJump.bytes` is the label's offset minus its own |
| where an instruction is       | `inh jclass`, `inh jmethod`, `inh insnIndex` (with `code[i] <- i`)                       |
| control flow graph            | `syn JMethod.controlFlow = graphOf(...)`: edges to the next instruction and to jump targets |
| `max_stack`                   | `circular(0) JInsn.stackIn`: the deepest stack of the predecessors, a fixpoint around loops |
| stack effect of calls         | the `Descriptor` text parser reads method descriptors: `(I[ILjava/lang/String;)V`       |
| checking the IR               | `coll JClass.problems`: jumps to undefined labels, empty methods                        |
| reading class files back      | the `ClassFile` binary parser: `0xCAFEBABE`, `@u2`, `@u4`, `@bytes(n)`, `constant[count - 1]` |
| a listing like `javap -c`     | `syn JClass.listing`, `syn JInsn.text`                                                   |

The class files are version 49 (Java 5), which needs no `StackMapTable`. Current JVMs still verify and load them.

### kiln.forge: the front end

| What                          | How                                                                                     |
|-------------------------------|-----------------------------------------------------------------------------------------|
| syntax                        | `parser Kiln` with `skip` (comments) and `keywords`; an abstract rule `expr` with `@prefix` and `@infixLeft` operators; `?`, `*` and `!` predicates; `spanOf` for positions |
| scopes                        | `inh scope`: a `Block` passes the scope after statement `i - 1` to statement `i` (`stmts[i] <- ...`); `syn VarDecl.after` adds the variable and a JVM slot |
| locals per function           | `coll Function.slots`, contributed by every `var`                                       |
| types                         | `syn Expr.type`, with `match` on lists of types and guards                              |
| control flow                  | `graph cfg: Function` with `flow`s per statement; ports `onTrue`/`onFalse`, inherited ports `break`/`return`; `bound(onTrue)` makes an expression a condition; `Bool(value)` takes one branch only |
| missing returns, dead code    | `Function.fallsOff` (is `exit("next")` reachable?), `Stmt.reachable`                    |
| values that are never read    | `circular([]) Vertex.liveIn` / `liveOut` over the CFG, on JVM slots                      |
| diagnostics                   | `coll Program.diagnostics`, contributed by expressions, statements and functions        |
| code generation               | `syn Stmt.code` and `syn Expr.code` build JVM IR nodes; labels come from `syn Labeled.label`, an interface implemented by `If`, `While` and `Binary` (`for If impl Labeled`) |
| properties of enums           | `val Op.opcode`, `val Cond.delta`, `val Type.descriptor`, `val Type.slot`, `val Diagnostic.repr`: computed from the value, read like fields (`this.op.opcode`); nodes use `syn` instead (`syn Function.descriptor`) |

Kiln needs no `ext fun`s. String literals are decoded with slices and the standard library
(`literal[1:-1].unescape()`), numbers are converted with `str.toInt()` and `int.str()`, and constants are encoded with
`str.utf8()`. The sets of live slots are lists combined with `union` and `-`, and `max_stack` uses `int.max`. The only
Kotlin code is the command line driver, [Main.kt](../../examples/kiln/src/kiln/Main.kt).

## The Kotlin driver

`kilnc <file.kiln> [-d <dir>] [--listing] [--cfg] [--run]` writes `<File>.class`, named after the source file.
`--listing` prints the JVM code, `--cfg` prints the control flow graph of every function in Graphviz' dot format, and
`--run` runs the class in the compiler's own JVM. `./gradlew test` compiles and runs Kiln programs
(`src/test/kotlin/KilnTest.kt`).

## The compiler in other languages

Forge generates the Kiln compiler in every target. The directories `java`, `python`, `cpp`, `rust`, `ocaml` and
`javascript` in [examples/kiln](../../examples/kiln) each contain a command line driver for that language, and all
of them write the same class files. For Rust, for example:

```bash
build/install/forge/bin/forge -f examples/kiln/kiln.forge -t rust -d build/kiln-rust
cp examples/kiln/rust/*.rs build/kiln-rust/ && rustc -O build/kiln-rust/kilnc.rs -o build/kiln-rust/kilnc
build/kiln-rust/kilnc examples/kiln/programs/fib.kiln -d build/kiln && java -cp build/kiln Fib
```

The other targets are generated the same way with their `-t` and built in the output directory:

| Target   | Build and run                                                                        |
|----------|--------------------------------------------------------------------------------------|
| `python` | `python3 kilnc.py fib.kiln -d out`                                                   |
| `java`   | `javac -d classes *.java && java -Xss512m -cp classes Kilnc fib.kiln -d out`         |
| `cpp`    | `g++ -std=c++17 -O1 -pthread kilnc.cpp -o kilnc && ./kilnc fib.kiln -d out`          |
| `rust`   | `rustc -O kilnc.rs -o kilnc && ./kilnc fib.kiln -d out`                              |
| `ocaml`  | `ocamlopt kiln.ml kilnc.ml -o kilnc && ./kilnc fib.kiln -d out`                      |
| `javascript` | `node kilnc.js fib.kiln -d out` (Node.js 18+)                                    |

The JavaScript compiler also runs in the browser. Generate `kiln.js` next to
[javascript/index.html](../../examples/kiln/javascript/index.html), serve the directory and open the page, which
compiles Kiln source and offers the class file for download:

```bash
build/install/forge/bin/forge -f examples/kiln/kiln.forge -t javascript -d build/kiln-js
cp examples/kiln/javascript/* build/kiln-js/ && cd build/kiln-js && python3 -m http.server 8000
```

---

← [VS Code and the language server](../tools/vscode.md) · [Forge documentation](../README.md) · Next: [Working on Forge](../development.md) →
