import com.leko.forge.analysis.Analyzer
import com.leko.forge.context.Context
import com.leko.forge.parse.parseForge
import com.leko.forge.util.Log
import com.leko.forge.util.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Static checks of local bindings, functions as values, generic records and enums, tuples, traits, modules, long
 * and string interpolation. What the programs compute is tested by language.forge on every target.
 */
class LanguageCheckTest {

    private fun errors(source: String): List<String> {
        val context = Context()
        Analyzer.instance(context).analyze(source.parseForge())
        return Log.instance(context).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message }
    }

    private fun assertError(fragment: String, source: String) {
        val errors = errors(source)
        assertTrue(errors.any { fragment in it }, "expected an error containing '$fragment', got $errors")
    }

    private fun assertOk(source: String) = assertEquals(emptyList(), errors(source))

    @Test
    fun whereBindings() {
        assertOk("fun f(): int = a + b where a = 1, b: int = a * 2")
        // in any order, in the order of their dependencies
        assertOk("fun f(): int = a where a = b + 1, b = 2")
        assertOk("fun f(): int = a + b where a = 1 where b = 2")
        assertOk("fun f(t: (int, str)): str = s where (n, s) = t")
        assertError("depend on each other", "fun f(): int = a where a = b, b = a")
        assertError("already defined in this 'where'", "fun f(): int = a where a = 1, a = 2")
        assertError("expected type 'str'", "fun f(): str = a where a: str = 1")
        assertError("is not a tuple of 2 values", "fun f(): int = a where (a, b) = 1")
        // the where of an if is for all of it
        assertOk("fun f(c: bool): int = if c then x else x + 1 where x = 3")
    }

    @Test
    fun diagnosticRules() {
        val nodes = "node E\nnode V(name: str): E\n"
        assertOk(nodes + "error V if this.name == \"\": \"empty name\" code \"E1\"\nwarning E if this is V: \"a \" + (this as V).name\ninfo V if true: \"x\"\n" +
            "fun f(e: E): List<str> = diag::diagnosticsOf(e, []).map { it.format(\"\") }")
        assertError("node 'W' not found", nodes + "error W if true: \"x\"")
        assertError("expected type 'bool'", nodes + "error V if this.name: \"x\"")
        assertError("expected type 'str'", nodes + "error V if true: 1")
        assertError("expected type 'str'", nodes + "error V if true: \"x\" code 1")
        // error, warning, info and code are names elsewhere
        assertOk("fun error(warning: int, code: int): int = warning + code\nfun info(): int = error(1, 2)")
        // the types of the standard library do not take the names of the program
        assertOk("record Diagnostic { line: int }\nenum Severity { ERROR }\nfun f(): diag::Severity = diag::Severity.ERROR")
    }

    @Test
    fun errorRecovery() {
        val grammar = """
            node S
            node Let(name: str): S
            node Bad(message: str, name: str?): S
            parser P
            rule P.stmt: S
            rule P.ident: str -> '[a-z]+'
        """.trimIndent()
        // the labels of the alternative are optional in its recovery; error is a ParseError
        assertOk(grammar + "\nrule P.stmt: Let -> 'let' ^ name: ident ';' { Let(name) }\n" +
            "    recover while !';' then ';'? { Bad(error.message + error.span.text + error.expected[0], name) }")
        assertError("expected type 'str' but got str?", grammar + "\nrule P.stmt: Let -> 'let' ^ name: ident ';' { Let(name) }\n" +
            "    recover while !';' { Bad(name, null) }")
        // the error node is one of the rule, not of the alternative
        assertError("expected type 'S' but got int", grammar + "\nrule P.stmt: Let -> 'let' ^ name: ident ';' { Let(name) }\n" +
            "    recover while !';' { 1 }")
        // on an abstract rule there are no labels
        assertError("can not find 'name'", "node S\nnode Bad(name: str?): S\nparser P\nrule P.stmt: S\n" +
            "    recover while !';' { Bad(name) }\nrule P.stmt: S -> 'x' ^ name: '[a-z]+' { Bad(name) }")
        assertError("not found", grammar + "\nrule P.stmt: Let -> 'let' ^ name: ident { Let(name) } recover while !nothing { Bad(\"\", null) }")
        // Lang.ruleWithErrors(src) is a ParseResult of the rule's type
        assertOk(grammar + "\nrule P.stmt: Let -> 'let' name: ident { Let(name) }\n" +
            "fun f(src: str): List<str> = P.stmtWithErrors(src).errors.map { it.message } ++ [if P.stmtWithErrors(src).value is Let then \"let\" else \"\"]")
        assertError("expected type 'int'", grammar + "\nfun f(src: str): int = P.stmtWithErrors(src).value")
        // recover and while are names elsewhere
        assertOk("fun recover(while: int): int = while")
    }

    @Test
    fun functionsAsValues() {
        assertOk("fun twice(f: (int) -> int, x: int): int = f(f(x))\nfun g(): int = twice({ x -> x + 1 }, 1)")
        assertOk("fun inc(x: int): int = x + 1\nfun g(): (int) -> int = inc")
        assertOk("record R { f: (str) -> int }\nfun g(r: R): int = r.f(\"a\")")
        assertOk("fun g(): int = ({ x: int -> x * 2 })(3)")
        assertError("can not infer the type of parameter 'x'", "fun g(): bool = { x -> x } == null")
        assertError("is not a function", "fun g(x: int): int = x(1)")
        assertError("too many arguments", "fun g(f: (int) -> int): int = f(1, 2)")
        assertError("expected type '(int) -> int'", "fun g(): (int) -> int = { x: str -> 1 }")
        assertError("functions can not be compared", "fun g(f: (int) -> int, h: (int) -> int): bool = f == h")
    }

    @Test
    fun trailingLambdas() {
        assertOk("fun f(xs: List<int>): List<str> = xs.map { it + 1 }.filter { x -> x > 1 }.map() { it.str() }")
        assertOk("fun apply(f: (int) -> int): int = f(1)\nfun g(): int = apply { it * 2 } + apply { x -> x }")
        assertOk("fun now(f: () -> int): int = f()\nfun g(): int = now { 42 }")
        assertOk("fun g(xs: List<int>): int = xs.fold(0) { acc, x -> acc + x }")
        // a block after a match is its cases, also after a name or a call
        assertOk("fun f(x: int, a: int): int = match x { a -> a  _ -> 0 }\nfun g(xs: List<int>): int = match xs.reversed() { [a] -> a  _ -> 0 }")
        assertOk("fun g(xs: List<int>): str = match xs.map { it } { [1] -> \"one\"  _ -> \"\" }")
        // flows: the blocks of `if` and `for`
        assertOk("node F(body: S)\nnode S\nnode A(): S\nport p\ngraph cfg: F\nflow cfg: F(_) { entry(this); this -> next }\n" +
            "flow cfg: A { entry(this); if bound(p) { this -> p } else { this -> next } }")
        assertError("expected type '(int, int) -> int'", "fun f(g: (int, int) -> int): int = 1\nfun h(): int = f { 3 }")
    }

    @Test
    fun mapAndFoldInsteadOfComprehensions() {
        assertOk("fun f(xs: List<int>): List<int> = xs.map { it * 2 }\nfun g(xs: Set<int>): int = xs.fold(0) { acc, x -> acc + x }")
        // there is no comprehension any more: `for` is a syntax error in an expression
        assertTrue(runCatching { errors("fun f(xs: List<int>): List<int> = x * 2 for x in xs") }.let { it.isFailure || it.getOrThrow().isNotEmpty() })
        // functions may be recursive; attributes and constants must not depend on themselves
        assertOk("fun fact(n: int): int = if n == 0 then 1 else n * fact(n - 1)\nfun even(n: int): bool = if n == 0 then true else odd(n - 1)\n" +
            "fun odd(n: int): bool = if n == 0 then false else even(n - 1)")
        assertError("cyclic dependency", "node A(n: int)\nsyn A.x: int = f(this)\nfun f(a: A): int = a.x")
    }

    @Test
    fun genericTypes() {
        assertOk("record Pair<A, B> { a: A, b: B }\nfun f(): Pair<int, str> = Pair(1, \"x\")\nfun g(p: Pair<int, str>): str = p.b")
        assertOk("enum Option<T> { NONE, SOME(v: T) }\nfun f(): Option<int> = Option.NONE\nfun g(o: Option<int>): int = match o { Option.SOME(v) -> v  _ -> 0 }")
        assertError("takes 2 type arguments, not 1", "record Pair<A, B> { a: A, b: B }\nfun f(p: Pair<int>): int = 1")
        // what is expected binds the type arguments: the argument is reported
        assertError("expected type 'int' but got str", "record Pair<A, B> { a: A, b: B }\nfun f(): Pair<int, str> = Pair(\"a\", \"b\")")
        assertError("expected type 'int' but got str", "enum Option<T> { NONE, SOME(v: T) }\nfun g(o: Option<str>): int = match o { Option.SOME(v) -> v  _ -> 0 }")
    }

    @Test
    fun tuples() {
        assertOk("fun f(t: (int, (str, bool))): bool = t.1.1")
        assertOk("fun f(): str = match (1, \"a\") { (1, s) -> s  _ -> \"\" }")
        assertError("has no element 2", "fun f(t: (int, str)): int = t.2")
        assertError("expected type '(int, str)'", "fun f(): (int, str) = (\"a\", 1)")
    }

    @Test
    fun traitsAndBounds() {
        val trait = "trait Named { fun name(): str }\nrecord Dog { n: str }\nfun Dog.name(): str = this.n\n"
        assertOk(trait + "fun <T: Named> f(x: T): str = x.name()\nfun g(): str = f(Dog(\"a\"))")
        assertError("'int' is not a 'Named': it needs fun int.name(): str", trait + "fun <T: Named> f(x: T): str = x.name()\nfun g(): str = f(1)")
        assertError("add the bound", trait + "fun <T: Named> f(x: T): str = x.name()\nfun <U> g(x: U): str = f(x)")
        assertError("method 'T.size' not found", "fun <T> f(x: T): int = x.size()")
        assertOk("fun <T: Comparable> f(a: T, b: T): bool = a < b\nfun g(): bool = f(\"a\", \"b\") && f(1, 2)")
        assertError("is not a 'Expr'", "node Expr\nnode Num(n: int): Expr\nfun <T: Expr> f(x: T): int = 1\nfun g(): int = f(1)")
        assertError("a bound is a trait or a type", "fun <T, U: T> f(x: U): int = 1")
    }

    @Test
    fun operatorsOfTraits() {
        val trait = "trait Addable { op fun plus(other: Self): Self }\nfun <T: Addable> twice(x: T): T = x + x\nrecord V { n: int }\n"
        assertOk(trait + "op fun V.plus(o: V): V = V(this.n + o.n)\nfun f(): V = twice(V(1))")
        // an operator of a trait needs an operator of the type; a plain fun does not do
        assertError("it needs op fun V.plus(other: V): V", trait + "fun V.plus(o: V): V = V(this.n + o.n)\nfun f(): V = twice(V(1))")
        // a member that is no operator can not be used as one, but an op fun of the type can be its member
        assertError("can not apply '+'", "trait P { fun plus(other: Self): Self }\nfun <T: P> f(x: T): T = x + x")
        assertOk("trait P { fun plus(other: Self): Self }\nfun <T: P> f(x: T): T = x.plus(x)\nrecord V { n: int }\nop fun V.plus(o: V): V = o\nfun g(): V = f(V(1))")
        // traits may have operators of different signatures; the rules of operators hold for them
        assertOk("trait A { op fun get(i: int): str }\ntrait B { op fun get(k: str): int }")
        assertError("operator 'get' takes 1 parameter", "trait A { op fun get(i: int, j: int): str }")
        assertError("operator 'compareTo' returns an int", "trait A { op fun compareTo(o: Self): bool }")
        assertError("an operator is a fun, not a val", "trait A { op val size: int }")
    }

    @Test
    fun attributesAndFieldsAreValsOfTraits() {
        val program = "trait Typed { val type: str }\nfun <T: Typed> typed(x: T): str = x.type\nnode Expr\nnode Num(v: int): Expr\n" +
            "syn Expr.type: str\nsyn Num.type: str = \"int\"\nrecord R { type: str }\n"
        assertOk(program + "fun f(e: Expr): str = typed(Num(1)) + typed(e) + typed(R(\"r\"))")
        assertOk("trait Sized { val size: int }\nfun <T: Sized> s(x: T): int = x.size\nnode N(size: int)\nfun f(): int = s(N(1))")
        assertError("'type' of R is a int, not a str", program.replace("record R { type: str }", "record R { type: int }") + "fun f(): str = typed(R(1))")
        // an inherited attribute is read on `this` only
        assertError("it needs val A.env: int", "trait E { val env: int }\nfun <T: E> f(x: T): int = x.env\nnode A(n: int)\ninh env: int = 0\nfun g(): int = f(A(1))")
    }

    @Test
    fun modules() {
        assertOk("mod a { record R { x: int }\nfun make(): R = R(1) }\nfun f(): int = a::make().x")
        assertOk("mod a { record R { x: int } }\nuse a\nfun f(r: R): int = r.x")
        assertOk("mod a { record Item { x: int } }\nmod b { record Item { y: int } }\nfun f(i: a::Item, j: b::Item): int = i.x + j.y")
        assertError("can not find module 'nope'", "fun f(): int = nope::g()")
        assertError("module 'a' has no 'g'", "mod a { fun h(): int = 1 }\nfun f(): int = a::g()")
        assertError("can not find module or declaration 'nope'", "use nope")
        assertError("is ambiguous", "mod a { fun g(): int = 1 }\nmod b { fun g(): int = 2 }\nuse a\nuse b\nfun f(): int = g()")
        assertError("a list pattern is written with spaces", "fun f(xs: List<int>): int = match xs { x::rest -> x  _ -> 0 }")
    }

    @Test
    fun modulesAcrossFiles() {
        val dir = kotlin.io.path.createTempDirectory("forge").toFile()
        java.io.File(dir, "lib.forge").writeText("mod lib { record Item { x: int }\nfun make(): Item = Item(1) }\nuse lib\nfun libOwn(): int = make().x")
        fun check(main: String): List<String> {
            val file = java.io.File(dir, "main.forge").apply { writeText(main) }
            val context = Context()
            Analyzer.instance(context).analyze(file.parseForge())
            return Log.instance(context).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message }
        }
        assertEquals(emptyList(), check("import \"lib.forge\"\nfun f(): int = lib::make().x + libOwn()"))
        assertEquals(emptyList(), check("import \"lib.forge\"\nuse lib\nfun f(i: Item): int = make().x + i.x"))
        // the `use` of lib.forge is for lib.forge
        assertTrue(check("import \"lib.forge\"\nfun f(): int = make().x").any { "make" in it })
        dir.deleteRecursively()
    }

    @Test
    fun longsAndInterpolation() {
        assertOk("fun f(): long = 1 + 2L\nfun g(): long = 5\nfun h(x: long): int = x as int")
        assertError("expected type 'int' but got long", "fun f(): int = 1L")
        assertOk("record R { x: int }\nfun R.str(): str = \"r\"\nfun f(r: R): str = \"a ${'$'}{r} ${'$'}{1 + 1} ${'$'}{\"b\"}\"")
        assertError("can not be put into a string", "fun f(xs: List<int>): str = \"${'$'}{xs}\"")
        // $name without braces
        assertOk("fun f(n: int, s: str): str = \"${'$'}n and ${'$'}s\"\nfun g(): str = \"\\${'$'}n\"")
        assertError("can not find 'nope'", "fun f(): str = \"${'$'}nope\"")
        assertOk("fun f(): int = TODO(\"later\")")
        assertError("can not be put into a string", "fun f(x: int?): str = \"${'$'}{x}\"")
    }

    @Test
    fun traitsAsParameterTypes() {
        val named = "trait Named { fun name(): str }\nrecord Dog { label: str }\nfun Dog.name(): str = this.label\n"
        assertOk(named + "fun hello(x: Named): str = \"hi \" + x.name()\nfun f(): str = hello(Dog(\"rex\"))")
        // each parameter is a type of its own
        assertOk("fun both(a: Printable, b: Printable): str = a.str() + b.str()\nfun f(): str = both(1, \"a\")")
        assertOk(named + "fun all(xs: List<Named>): str = xs.map { it.name() }.join(\",\")\nfun f(): str = all([Dog(\"a\")])")
        // messages name the trait
        assertError("but got Named", named + "fun f(x: Named): int = x")
        assertError("is not a 'Named'", named + "fun hello(x: Named): str = x.name()\nfun f(): str = hello(1)")
    }

    @Test
    fun postfixAndTypeOperatorsBindLikeKotlin() {
        // `!!` is postfix, `as` binds tighter than the arithmetic operators, `is` tighter than `==`, `&&` and `||`
        assertOk("record B { n: int? }\nfun f(a: int, b: B): int = a + b.n!! * -b.n!!")
        assertOk("fun f(a: int, x: int?): int = a + x as int")
        assertOk("node A(n: int)\nfun f(c: bool, a: A?): bool = c || a is A")
        assertOk("node A(n: int)\nfun f(a: A?): bool = a is A == true")
    }

    @Test
    fun matchWithAName() {
        // a new name matches everything and names the value; a name in scope is compared with
        assertError("unreachable case", "fun f(x: int, n: int): int = match x { n -> 1  m -> m }\nfun g(x: int): int = match x { m -> m  _ -> 0 }")
        assertOk("fun f(x: int): int = match x { 0 -> 1  n -> n * 2 }")
        assertOk("fun f(x: int?): int = match x { null -> 0  n -> n!! }")
        assertOk("const LIMIT = 3\nfun f(x: int): int = match x { LIMIT -> 0  _ -> 1 }")
        // the names a case binds are its own
        assertError("can not find 'v'", "enum O { SOME(v: int), NONE }\nfun f(o: O): int = match o {\n O.SOME(v) -> v\n _ -> v\n}")
        // it covers all values: a case after it is never reached
        assertError("unreachable case", "fun f(x: int): int = match x { n -> n  0 -> 1 }")
        assertError("does not cover", "const LIMIT = 3\nfun f(x: int): int = match x { LIMIT -> 0 }")
    }

    @Test
    fun isOnInterfacesThatANodeImplementsBoth() {
        val nodes = "node Stmt\nnode Def\nnode Fun(name: str): Def\nfor Fun impl Stmt\nnode Var(name: str): Def\nnode Skip(): Stmt\n"
        assertOk(nodes + "fun f(s: Stmt): bool = s is Def\nfun g(d: Def): Stmt = d as Stmt")
        // no node is both
        assertError("can not cast", "node Stmt\nnode Def\nnode Var(name: str): Def\nnode Skip(): Stmt\nfun f(s: Stmt): bool = s is Def")
    }

    @Test
    fun emptyLiteralsTakeTheTypeOfTheOtherBranches() {
        assertOk("fun f(c: bool): int = xs.size where xs = if c then [] else [1]")
        assertOk("fun f(c: int): int = xs.size where xs = match c { 0 -> []  1 -> [\"a\"]  _ -> [\"b\", \"c\"] }")
        assertOk("fun f(c: bool): int = m.size where m = if c then {:} else {\"a\": 1}")
        assertError("can not infer", "fun f(): int = xs.size where xs = []")
    }

    @Test
    fun inhBlocksWithWhere() {
        val nodes = "node B(items: List<B>, first: B?)\ninh depth: int = 0\n"
        assertOk(nodes + "inh B.depth { items[i] <- d + i  first <- d } where d = this.depth + 1")
        assertError("can not find 'nope'", nodes + "inh B.depth { items[i] <- nope } where d = this.depth")
    }

    @Test
    fun attributesMayRecurseThroughTheTree() {
        // the same attribute of a child is no cycle, also of a child of the same kind of node
        assertOk("node L(next: L?)\nsyn L.len: int = if this.next == null then 1 else 1 + this.next.len")
        assertOk("node T(kids: List<T>)\nsyn T.count: int = this.kids.fold(1) { acc, k -> acc + k.count }")
        assertError("cyclic dependency", "node A(n: int)\nsyn A.x: int = this.y\nsyn A.y: int = this.x")
    }
}
