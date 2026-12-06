# TODO

Things found while writing the TScript compiler in Forge (`examples/tscript`), grouped by project.
"Must" items are bugs or limitations that were hit; "could" items are improvements.

## Forge (the compiler)

### Must

- [x] **Kotlin target: an enum variant named like its enum does not compile.** (fixed in Kotlin and Java)
  `enum Type { ..., Type(reflected: Type) }` generates a nested class `Type.Type` that shadows `Type` inside the
  sealed class, so every `Type` in it means the variant (Kotlin errors "expected 'Type' but got 'Type.Any'").
  Fix: qualify the enum's own name in the generated code (`tscript.Type`), or report an error in Forge.
  Workaround in tscript.forge: the variant is `Type.TypeOf`.
- [x] **Optional lists of nodes are not children.** (fixed: `List<N>?` holds children, also with `args[i] <-`) A field `superArgs: List<Argument>?` is not in `__children`
  and not claimed: its nodes get no inherited attributes (only the defaults) and collections do not visit them,
  so their errors are silently lost. Either support `List<N>?` like `List<N>`, or report an error/warning for it.
  Workaround: `callsSuper: bool, superArgs: List<Argument>`.
- [x] **Nodes built inside a list or lambda of a parser producer get no span.** (fixed: they get the rule's span)
  `{ ds.map { VarDef(it.0, it.1) } }` or `{ [Function(...)] }`: only the node the rule returns gets the rule's span,
  so `spanOf` is null for the others (diagnostics at 0:0). Could give nodes without a span the span of the rule that
  produced them (all nodes in the produced value). Workaround: a rule per definition.
- [x] (documented in the attributes reference) **Collections do not visit forward trees, so attributes that number nodes through a `coll` break for nodes
  in a `by` tree** (`root.functions.indexOf(copy)` is -1). This is documented behaviour, but it makes `by` hard to
  combine with numbering; worth a note in the docs or a way to include forward trees.

### Could

- [x] (done: `!!` is postfix, `as` above `*`, `is` below `in`) Precedence of `!!`, `as` and `is`: they bind looser than every binary operator (`a || b is T` is
  `(a || b) is T`, `it + x!!.y` is `(it + x)!!.y`, `!x!!.y` is `(!x)!!.y`). Surprising coming from Kotlin; consider
  making them postfix/high precedence, or warn when the left side is a binary expression.
- [x] (done) `inh X.a { ... } where ...` is a syntax error; a `where` for all equations of an inh block would avoid helper
  syn attributes.
- [x] (done: a new name binds) `match` with a binding catch-all (`t -> ...`) is not supported ("can not find 't'"); only `_`.
- [x] (done) `x is Def` on a `Stmt` is an error when the interfaces are unrelated (`can not cast 'Stmt' to 'Def'`), even
  though a node can implement both (`for Function impl Stmt`). Should be allowed when some node implements both.
- [x] (documented in Targets; the generated code was already safe) Node names that equal Kotlin types (`String`, `Int`, `Array`) shadow them for hand written Kotlin in the same
  package. Could generate nodes with a prefix/escape, or document it (drivers need `import kotlin.String`).
- [x] (done for `if` and `match` branches; inference from later uses is not done) Empty list literals in `where` bindings and `if` branches often need a type (`e: List<Insn> = if ...`);
  inference from the other branch / the use would help.
- [ ] A static attribute cycle check would have caught `Function.declType -> Parameter.type -> Identifier.type ->
  scope -> globalDecls -> Function.declType` at compile time; it was only found at run time ("depends on itself").
- [x] (done: `str.doubleBits(): long`) std: a way to get the IEEE 754 bits of a 64-bit float (`float` is 32-bit), e.g. a `double` type or
  `str.doubleBits(): long`. tscript.forge needs an `ext fun str.realBits()` for this, so it only works in Kotlin.

## tscript.forge (examples/tscript)

### Must

- [x] (tscript.forge uses `str.doubleBits()` of std now) Implement `ext fun str.realBits(): long` for the other targets (Java, Python, C++, Rust, OCaml, JavaScript),
  or replace it by Forge code (decimal to double needs big integers for correct rounding), so the compiler builds
  in every target like Kiln.
- [ ] Imports are only checked at the bytecode level (the VM crashes on every `import`, see Tscript9 below). Run the
  import tests (`utils`/`usemod`/`derivedmod` style) once the VM is fixed.

### Could

- [ ] A README for the example (usage, what differs from the Java compiler), and a section in `docs/examples/`
  like the one for Kiln.
- [ ] Differential tests in the build: compile the programs of `Tscript9-with-JIT/src/test/resources` with both
  compilers, run both on the VM and compare (currently a script in the scratchpad: all 36 pass).
- [ ] `NEW_LINE` only when the line changes (Tscript9 emits it when the line increases); now every statement emits
  one. Calls spanning lines report the statement's line.
- [ ] Functions end with `PUSH_NULL, RETURN` even after an explicit `return` (dead, but harmless).
- [ ] Constant parameters (`function f(const x)`) are parsed but not checked: assigning to them is no error.
- [ ] Assignments to closures store into a register (as Tscript9 does) while reads use `LOAD_NAME`, so a closure
  that is assigned and read again reads the old value. Needs a VM instruction to store a member of the function, or
  report an error.
- [ ] Nested functions can not use the variables of the enclosing function (an error now; Tscript9 compiles it to
  wrong registers). Could suggest closures in the message, or lift them into closures automatically.
- [ ] Names after `use` are looked up at run time (`LOAD_NAME`), which also hides local variables (Tscript9's
  semantics). Could resolve locals statically and only unknown names dynamically.
- [ ] Type checks: classes (`Complex`) and unions are treated as unknown; variables are `Any`. Could infer the types
  of constants and of never reassigned variables (without the cycle through the scope: store the declaring node in
  `Local` and compute the type lazily).
- [ ] Warnings like Kiln: unreachable code, unused variables, statements after `return`.
- [ ] Constant folding of literal expressions; a `-opt` style peephole pass on the instructions.
- [ ] Error recovery in the parser (now the first syntax error stops the compilation).
- [ ] Super classes are resolved by qualified name over all classes of the file; classes declared inside functions
  can collide with top level classes of the same name.
- [ ] More than 128 globals / registers is an error; could spill to a dictionary or arrays if programs need it.

## Tscript9 (the VM and the Java compiler)

### VM

- [ ] **Imports crash**: `IMPORT` runs the entry point of the imported module with a null owner
  (`VirtualFrame` requires one: `NullPointerException` in `VirtualFrame.<init>`). Happens with the Java compiler's
  bytecode too, in `-m` and project mode.
- [ ] Named arguments are ignored: `greet(who = "you")` passes "you" as the first parameter (`CALL_MAPPED`).
- [ ] 1-byte instruction arguments are read as signed bytes (`LOAD_GLOBAL`, `STORE_GLOBAL`, `LOAD_LOCAL`,
  `STORE_LOCAL`, `MAKE_ARRAY`, `MAKE_DICT`, `CALL_*`): more than 127 globals, registers or elements crash the VM
  (`Index -128 out of bounds`). Read them unsigned (`& 0xFF`), or widen them to 2 bytes.
- [ ] `Array + Array` is not supported ("can not add Array and Array").

### Java compiler

- [ ] `break` out of a `for` loop leaves the iterator on the stack: nested `for` loops with `break` iterate the
  wrong iterator (`for x in [1,2,3] do for y in [10,20] do { if y == 20 then break; print(x*y); }` prints only 10).
- [ ] `continue` inside a `switch` jumps to address 0 (the switch only resolves `break`).
- [ ] `break` in a `switch` case skips the `POP` of the switch value (stack leak).
- [ ] Assigning a namespace variable from a namespace function fails at run time ("can not find static member").
- [ ] Calling a static method from outside its class fails at run time (`Animal.count()`: "Type has no member").
- [ ] Chained assignment to a member (`a.x = b = 1`) duplicates the object instead of the value.
- [ ] Assignment after `use` stores into global 0 (unknown symbols have address 0).
- [ ] Nested functions read the enclosing function's variables from their own registers (wrong values).
- [ ] `stack size < 0` assertion for some class code (e.g. the `Counter` class with `n += 1; return this;`).
- [ ] Lexer: identifiers can not contain digits (`x1` is `x` `1`); `_` in numbers calls `consume()` (token) instead
  of skipping the character; an escaped `\"` ends the string.
- [ ] Constant pool: `RANGE` entries are written with 1-byte references (the loader reads 2), `ARRAY` and
  `DICTIONARY` entries are written without their index and tag.
- [ ] Function order in the file is that of a `HashSet` (not deterministic).
- [ ] `import a.b.c` imports module `a` and reads `b.c` as members: modules with dotted names can not be imported.
- [ ] Super classes from imports only work with a one-name chain (`class A: utils.Base` is not found).


## Intellij Plugin

- [x] Must: Ide runs often times out of memory when opening or working with a .forge file a longer time.
The bigger the file the more it's a problem. (fixed: every analysis leaked its trees through the map of string
interpolations; a test in forge-ide-core checks that analyses keep no trees)
