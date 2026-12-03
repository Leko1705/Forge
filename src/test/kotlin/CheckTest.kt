import com.leko.forge.analysis.Analyzer
import com.leko.forge.context.Context
import com.leko.forge.parse.ImportException
import com.leko.forge.parse.parseForge
import com.leko.forge.util.Log
import com.leko.forge.util.Severity
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Static checks of the new declarations. */
class CheckTest {

    private fun errors(source: String): List<String> {
        val context = Context()
        Analyzer.instance(context).analyze(source.parseForge())
        return Log.instance(context).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message }
    }

    private fun assertError(fragment: String, source: String) {
        val errors = errors(source)
        assertTrue(errors.any { fragment in it }, "expected an error containing '$fragment', got $errors")
    }

    private val language = """
        node Function(body: Stmt)
        node Stmt
        node Skip(): Stmt
        node While(cond: Expr, body: Stmt): Stmt
        node Expr
        node Var(name: str): Expr
        port onTrue, onFalse
        graph cfg: Function
    """

    @Test
    fun safeCallsAreOfOptionalTypes() {
        val chain = "record R { a: int, next: R?, s: str? }\nfun R.twice(): int = this.a * 2\n"
        assertEquals(emptyList(), errors(chain + "fun f(r: R?): int? = r?.a\nfun g(r: R?): int? = r?.next?.twice()\n" +
            "fun h(r: R?): str = r?.s?.upper() ?: \"-\"\nfun k(r: R?): R? = r?.next"))
        // the result may be null
        assertError("expected type 'int' but got int?", chain + "fun f(r: R?): int = r?.a")
        // a safe call does not cover the rest of the chain, as in Kotlin
        assertError("expected type 'R' but got R?", chain + "fun f(r: R?): int? = r?.next.a")
        // on a value that is never null: a warning, and the type of the member
        val context = Context()
        Analyzer.instance(context).analyze((chain + "fun f(r: R): int = r?.a").parseForge())
        val diagnostics = Log.instance(context).diagnostics
        assertEquals(emptyList(), diagnostics.filter { it.severity == Severity.ERROR }.map { it.message })
        assertTrue(diagnostics.any { it.severity == Severity.WARNING && "unnecessary safe call" in it.message }, diagnostics.toString())
    }

    private fun warnings(source: String): List<String> {
        val context = Context()
        Analyzer.instance(context).analyze(source.parseForge())
        return Log.instance(context).diagnostics.filter { it.severity == Severity.WARNING }.map { it.message }
    }

    @Test
    fun aValueIsNotNullWhereAConditionShowsIt() {
        assertEquals(emptyList(), errors(
            "record R { a: int, next: R? }\n" +
            "fun f(x: int?): int = if x != null then x + 1 else 0\n" +
            "fun g(x: int?): int = if x == null then 0 else x * 2\n" +
            "fun h(r: R?): int = if r != null && r.next != null then r.next.a else -1\n" +
            "fun k(x: int?): bool = x == null || x > 3\n" +
            "fun l(x: int?, y: int?): int = if !(x == null || y == null) then x + y else 0\n" +
            "fun m(x: int?): List<int> = if x != null then [1].map { it + x } else []\n" +
            "node Fn(body: Expr)\nnode Expr\nnode Return(expr: Expr): Expr\ninh function: Fn? = null\ncoll Fn.returned: int? = null\n" +
            "contrib Return -> this.function!!.returned = if returned != null then returned + 1 else 0"))
        // where the condition does not show it
        assertError("can not apply '+' on int? and int", "fun f(x: int?): int = if x == null then x + 1 else 0")
        assertError("can not apply '+' on int? and int", "fun f(x: int?, y: int?): int = if x != null || y != null then x + 1 else 0")
        assertError("can not apply '+' on int and int?", "fun f(x: int?): int = (if x != null then 1 else 0) + x")
    }

    @Test
    fun checksOfValuesThatAreNeverNullAreWarnings() {
        assertEquals(listOf("unnecessary '!!': the value is a 'int', which is never null"), warnings("fun f(x: int): int = x!!"))
        // also after a smart cast
        assertEquals(listOf("unnecessary '!!': the value is a 'int', which is never null"), warnings("fun f(x: int?): int = if x != null then x!! else 0"))
        assertEquals(listOf("the condition is always false: the value is a 'int', which is never null"), warnings("fun f(x: int): bool = x == null"))
        assertEquals(listOf("the condition is always true: the value is a 'int', which is never null"), warnings("fun f(x: int): bool = null != x"))
        assertEquals(emptyList(), warnings("fun f(x: int?): int = x!!\nfun g(x: int?): bool = x == null\nfun <T> h(x: T): bool = x == null"))
    }

    @Test
    fun anOptionalTypeWhoseValuesAreNeverNullIsAWarning() {
        val nodes = "node Expr\nnode Function(body: Expr)\nnode Return(e: Expr): Expr\n"
        assertEquals(listOf("unnecessary '?': no value of attribute 'function' is null, so it can be a 'Function'"), warnings(nodes +
            "inh function: Function? = fail(\"outside\")\ninh Function.function { body <- this }"))
        assertEquals(listOf("unnecessary '?': no value of function 'f' is null, so it can be a 'int'"), warnings("fun f(x: int): int? = x + 1"))
        assertEquals(listOf("unnecessary '?': no value of constant 'c' is null, so it can be a 'int'"), warnings("const c: int? = 1"))
        // all the equations of a syn attribute
        assertEquals(2, warnings(nodes + "syn Expr.size: int? = 1\nsyn Return.size: int? = 2").size)
        assertEquals(emptyList(), warnings(nodes +
            "syn Expr.size: int? = 1\nsyn Return.size: int? = null\n" +
            "inh depth: int? = null\ninh function: Function? = fail(\"outside\")\n" +
            "coll Function.returned: int? = null\ncontrib Return -> this.function!!.returned = 1\n" +
            "fun g(x: int?): int? = x\nfun <T> first(xs: List<T>): T? = xs[0]\nfun todo(): int? = TODO(\"later\")"))
    }

    @Test
    fun anElvisOnAValueThatIsNeverNullIsAWarning() {
        assertEquals(listOf("unnecessary '?:': the left side is a 'int', which is never null"), warnings("fun f(x: int): int = x ?: 0"))
        assertEquals(emptyList(), warnings("fun f(x: int?): int = x ?: 0\nfun <T> g(x: T, d: T): T = x ?: d\nfun h(): int = null ?: 1"))
    }

    private val types = "enum Type { Any, Integer, Array(of: Type), Pair(a: Type, b: Type) }\n"

    @Test
    fun matchesCoverEveryValue() {
        assertEquals(emptyList(), errors(types +
            // overlapping cases are fine: the first that matches wins
            "fun f(t: Type, k: Type): Type? = match (t, k) { (Type.Any, _) -> Type.Any  (_, Type.Any) -> Type.Any  (Type.Array(r), Type.Integer) -> r  _ -> null }\n" +
            "fun g(t: Type): int = match t { Type.Any -> 0  Type.Integer -> 1  Type.Array(Type.Any) -> 2  Type.Array(_) -> 3  Type.Pair(_, _) -> 4 }\n" +
            "fun h(xs: List<int>): int = match xs { [] -> 0  [x] -> x  h :: _ -> h }\n" +
            "fun b(v: bool, w: bool): int = match (v, w) { (true, true) -> 1  (false, _) -> 2  (_, false) -> 3 }\n" +
            "fun o(t: Type?): int = match t { null -> 0  Type.Any -> 1  _ -> 2 }"))
        assertError("'Type.Integer' is not matched", types + "fun f(t: Type): int = match t { Type.Any -> 0  Type.Array(_) -> 1  Type.Pair(_, _) -> 2 }")
        assertError("'Type.Array(Type.Integer)' is not matched", types +
            "fun f(t: Type): int = match t { Type.Any -> 0  Type.Integer -> 0  Type.Array(Type.Any) -> 1  Type.Array(Type.Array(_)) -> 2  Type.Array(Type.Pair(_, _)) -> 2  Type.Pair(_, _) -> 3 }")
        assertError("'(Type.Integer, Type.Integer)' is not matched", types + "fun f(t: Type, k: Type): int = match (t, k) { (Type.Any, _) -> 1  (_, Type.Any) -> 2  (Type.Array(_), _) -> 3  (Type.Pair(_, _), _) -> 4 }")
        assertError("'_ :: _ :: _' is not matched", "fun f(xs: List<int>): int = match xs { [] -> 0  [a] -> a }")
        assertError("'null' is not matched", types + "fun f(t: Type?): int = match t { Type.Any -> 1  Type.Integer -> 2  Type.Array(_) -> 3  Type.Pair(_, _) -> 4 }")
        assertError("'_' is not matched", "fun f(n: int): str = match n { 0 -> \"zero\"  1 -> \"one\" }")
        // a case with a guard covers nothing
        assertError("'true' is not matched", "fun f(v: bool): int = match v { true if v -> 1  false -> 2 }")
    }

    @Test
    fun everyCaseOfAMatchCanBeReached() {
        assertError("unreachable case", types + "fun f(t: Type): int = match t { Type.Any -> 1  Type.Any -> 2  _ -> 3 }")
        assertError("unreachable case", types + "fun f(t: Type, k: Type): int = match (t, k) { (Type.Any, _) -> 1  (Type.Any, Type.Integer) -> 2  _ -> 3 }")
        assertError("unreachable case", "fun f(n: int): int = match n { 0 -> 1  0 -> 2  _ -> 3 }")
        // `_ ->` after cases that match everything
        assertError("unreachable case", "fun f(v: bool): int = match v { true -> 1  false -> 2  _ -> 3 }")
        // also a case with a guard
        assertError("unreachable case", types + "fun f(t: Type): int = match t { Type.Any -> 1  Type.Any if true -> 2  _ -> 3 }")
    }

    @Test
    fun namesInAListMustDiffer() {
        assertError("field 'rhs' already defined for node Sub", "node Expr\nnode Sub(rhs: Expr, rhs: Expr): Expr")
        assertError("field 'a' already defined for record R", "record R { a: int, a: str }")
        assertError("field 'a' already defined for X", "enum E { X(a: int, a: int) }")
        assertError("item 'A' already defined for enum E", "enum E { A, A }")
        assertError("parameter 'x' already defined for f", "fun f(x: int, x: int): int = x")
        assertError("parameter 'y' already defined for P.g", "record P { a: int }\nfun P.g(y: int, y: int): int = y")
        assertError("parameter 'a' already defined for the lambda", "fun k(): (int, int) -> int = { a, a -> a }")
        assertError("field 'a' already defined for node m::X", "mod m { node X(a: int, a: int) }")
        // `_` is no name
        assertEquals(emptyList(), errors("fun k(): (int, int) -> int = { _, _ -> 1 }"))
    }

    @Test
    fun theTypesOfFieldsMustExist() {
        assertError("can not find 'Stmt'", "node Program(stmts: List<Stmt>)")
        assertError("can not find 'Missing'", "record R { a: Missing? }")
        assertError("can not find 'Missing'", "enum E { A(m: Missing) }")
        assertError("can not find 'Missing'", "node A(n: int)\ninh x: Missing = null")
        assertError("can not find 'Missing'", "const c: Map<str, Missing> = {:}")
        assertEquals(emptyList(), errors("node Stmt\nnode Program(stmts: List<Stmt>, names: Set<str>)\nrecord R { s: Stmt? }"))
    }

    @Test
    fun cyclesAreAllowedOnlyThroughCircularAttributes() {
        assertError("cyclic dependency", "node A(n: int)\nsyn A.x: int = this.y\nsyn A.y: int = this.x")
        assertEquals(emptyList(), errors("node A(n: int)\ncircular(0) A.x: int = this.y\nsyn A.y: int = this.x"))
        assertEquals(emptyList(), errors("node A(n: int)\ncircular(0) A.x: int = this.x"))
    }

    @Test
    fun circularAttributesAreTyped() {
        assertError("expected type 'int'", "node A(n: int)\ncircular(\"\") A.x: int = 0")
        assertError("expected type 'int'", "node A(n: int)\ncircular(0) A.x: int = \"a\"")
        assertError("defined as circular and as synthesized", "node A(n: int)\nsyn A.x: int = 0\ncircular(0) A.x: int = 0")
    }

    @Test
    fun flowsAreChecked() {
        assertEquals(emptyList(), errors(language + """
            flow cfg: Function(body) { entry(body); body -> next }
            flow cfg: Skip { entry(this); this -> next }
            flow cfg: While(cond, body) { entry(cond); onTrue(cond) -> body; onFalse(cond) -> next; body -> cond }
            flow cfg: Expr { entry(this); this -> onTrue with "true"; this -> onFalse with "false" }
        """))
        assertError("graph 'nope' not found", language + "flow nope: Skip { entry(this) }")
        assertError("a port of the node itself can not be connected", language + "flow cfg: Skip { entry(this); next -> this }")
        assertError("the port of a child can not be a target", language + "flow cfg: While(cond, body) { entry(cond); body -> onTrue(cond) }")
        assertError("can not be used in a flow", language + "flow cfg: Var(name) { entry(name) }")
        assertError("invalid flow statement", language + "flow cfg: Skip { this }")
        assertError("too many names", language + "flow cfg: Var(a, b) { entry(this) }")
        assertError("already defined", language + "flow cfg: Skip { entry(this) }\nflow cfg: Skip { entry(this) }")
        assertError("can only be used inside flows", language + "fun f(): bool = onTrue == null")
    }

    @Test
    fun graphsAreChecked() {
        assertError("can not be created directly", language + "fun f(s: Skip): Graph = Graph(s, [], [], null)")
        assertError("node 'Nope' not found", "graph g: Nope")
        assertError("not available on 'Vertex'", language + "inh depth: int = 0\nsyn Vertex.d: int = this.depth")
        assertEquals(emptyList(), errors(language + """
            fun calls(a: Function, b: Function): Graph = graphOf(a, [Edge(a, b, "calls")])
            fun firstOf(g: Graph): Vertex = g.entry
            fun isSkip(v: Vertex): bool = v is Skip
            fun asSkip(v: Vertex): Skip = v as Skip
        """))
        assertError("can not cast", language + "fun f(v: Var): Skip = v as Skip")
    }

    @Test
    fun fieldsMustNotHideAttributes() {
        assertError("same name as the inherited attribute", "node A(scope: int)\ninh scope: int = 0")
        assertError("same name as the attribute", "node A(x: int)\nsyn A.x: int = 0")
    }

    private val grammar = """
        node Expr
        node Num(v: str): Expr
        node Plus(l: Expr, r: Expr): Expr
        parser P
        rule P.expr: Expr
        rule P.expr: Num -> v:'\d+' { Num(v) }
    """

    @Test
    fun grammarsAreChecked() {
        assertEquals(emptyList(), errors(grammar + "rule P.expr: Expr @infixLeft(10) -> l:expr '\\+' r:expr { Plus(l, r) }"))
        assertError("operators are only allowed in abstract rules", grammar + "rule P.num: Expr @prefix(10) -> '-' e:num { e }")
        assertError("unknown operator", grammar + "rule P.expr: Expr @infix(10) -> l:expr '\\+' r:expr { Plus(l, r) }")
        assertError("has the shape", grammar + "rule P.expr: Expr @infixLeft(10) -> l:expr '\\+' { l }")
        assertError("has the shape", grammar + "rule P.expr: Expr @prefix(10) -> e:expr '-' { e }")
        assertError("has no alternatives", grammar + "rule P.stmt: Expr")
        assertError("can not infer parsed value", grammar + "rule P.pair: Expr -> '\\(' e:expr '\\)'")
        assertError("is not a 'Expr'", grammar + "rule P.expr: str -> 'x'")
        assertError("expected type 'Expr'", grammar + "rule P.other: Expr -> 'x'")
    }

    @Test
    fun parserOptionsAndBinaryPrimitives() {
        assertError("unknown option", "parser P fast")
        assertError("only be used in binary parsers", "parser P\nrule P.x: int -> @u1")
        assertError("only be used in binary parsers", "parser P\nrule P.x: str -> 0xCAFE")
        assertError("unknown primitive", "parser P binary\nrule P.x: int -> @u3")
        assertError("too few arguments", "parser P binary\nrule P.x: int -> @uint")
        assertEquals(emptyList(), errors("parser P binary\nrule P.x: List<int> -> n:@u1 xs:@uint(3)[n] { xs }"))
        assertEquals(emptyList(), errors("parser P skip '' keywords 'if' 'else'\nrule P.x: str -> '[a-z]+'"))
    }

    @Test
    fun constantsAreChecked() {
        assertEquals(emptyList(), errors("const a = b + 1\nconst b: int = 2\nconst s: str? = null\nfun f(): int = a"))
        assertError("expected type 'int' but got str", "const c: int = \"x\"")
        assertError("depends on itself", "const a = b\nconst b = a")
        assertError("depends on itself", "const a: int = a")
        assertError("already defined", "const d = 1\nconst d = 2")
        assertError("already defined", "fun d(): int = 1\nconst d = 2")
        assertError("can not use 'this'", "const g = this")
        assertError("cyclic dependency", "const e = f()\nfun f(): int = e")
        assertError("can not find 'x'", "fun f(x: int): int = c\nconst c = x")
    }

    @Test
    fun operatorsAreChecked() {
        val vec = "record V { x: int }\n"
        assertEquals(emptyList(), errors(vec + "op fun V.plus(o: V): V = V(this.x + o.x)\nop fun V.get(i: int): int = this.x\nfun f(a: V): int = (a + a)[0]"))
        assertError("is no operator", vec + "op fun V.add(o: V): V = o")
        assertError("takes 1 parameter", vec + "op fun V.plus(): V = this")
        assertError("returns an int", vec + "op fun V.compareTo(o: V): bool = true")
        assertError("two int?", vec + "op fun V.slice(a: int, b: int): V = this")
        assertError("needs a receiver", "op fun plus(a: int): int = a")
        assertError("can not apply '+'", vec + "fun f(a: V): V = a + a")
        // a function that is no operator does not define one
        assertError("can not apply '+'", vec + "fun V.plus(o: V): V = o\nfun f(a: V): V = a + a")
    }

    @Test
    fun collectionsAndBuiltinsAreChecked() {
        assertEquals(emptyList(), errors("fun f(): Set<int> = {1, 2} ++ {}\nfun g(): Map<str, int> = {:}\nfun h(): str = \"abc\"[1:].upper() + (1 << 2 >> 1 >>> 1).str()"))
        assertError("an empty map is {:}", "fun f(): Map<str, int> = {}")
        assertError("without spaces", "fun f(a: int): int = a < < 2")
        assertError("expected type 'int' but got str", "fun f(): List<int> = [1, 2][\"a\":]")
        assertError("not found", "fun f(): int = \"x\".nope()")
        assertError("not found", "fun f(): str = [1].join(\",\")")
        // fail fits wherever a value is expected
        assertEquals(emptyList(), errors("fun f(x: int?): int = x ?: fail(\"none\")\nfun g(b: bool): str = if b then \"x\" else fail(\"no\")\nfun h(): List<str> = fail(\"never\")"))
        assertError("expected type 'str' but got int", "fun f(): int = fail(1)")
        // functions and attributes can be of type Nothing; then they must not return
        assertEquals(emptyList(), errors(
            "node A(v: int)\nfun stop(m: str): Nothing = fail(\"stop: \" + m)\nfun again(): Nothing = stop(\"again\")\n" +
                "fun both(b: bool): Nothing = if b then stop(\"a\") else again()\nfun use(b: bool): int = if b then 1 else stop(\"no\")\n" +
                "syn A.never: Nothing = fail(\"never\")\nfun v(a: A): str = a.never"))
        assertError("expected type 'Nothing' but got int", "fun f(): Nothing = 1")
        assertError("expected type 'Nothing' but got str", "fun f(b: bool): Nothing = if b then fail(\"x\") else \"y\"")
        assertError("expected type 'Nothing' but got int", "node A(v: int)\nsyn A.never: Nothing = this.v")
        // methods of the program come before builtins
        assertEquals(emptyList(), errors("fun str.upper(): int = 1\nfun f(): int = \"a\".upper()"))
    }

    @Test
    fun genericFunctionsInferTheirTypeParameters() {
        val generic = "fun <T> first(xs: List<T>, d: T): T = match xs { x :: _ -> x  _ -> d }\nfun <T> List<T>.second(): T? = if this.size > 1 then this[1] else null\n"
        assertEquals(emptyList(), errors(generic + "fun f(): str = first([], \"y\")\nfun g(): int = [1, 2].second() ?: 0\nfun h(): List<int> = [[1]].second() ?: []"))
        assertError("expected type 'int' but got str", generic + "fun f(): int = first([\"a\"], \"b\")")
        assertError("expected type 'str' but got int", generic + "fun f(): str = first([\"a\"], 1)")
        assertError("expected type 'int?' but got str?", generic + "fun f(): int? = [\"a\"].second()")
        // a method for a specific receiver comes first
        assertEquals(emptyList(), errors(generic + "fun List<int>.second(): str = \"own\"\nfun f(): str = [1].second()\nfun g(): str? = [\"a\"].second()"))
    }

    @Test
    fun propertiesAreChecked() {
        assertEquals(emptyList(), errors("record P { x: int }\nenum E { A, B(n: int) }\nval P.double: int = this.x * 2\nval E.isA: bool = match this { E.A -> true  _ -> false }\n" +
            "val <T> List<T>.head: T? = if this.size > 0 then this[0] else null\nfun f(): int = P(1).double + ([3].head ?: 0) + (if E.A.isA then 1 else 0) + \"ab\".size"))
        assertError("a node has attributes instead of vals", "node N(x: int)\nval N.y: int = 1")
        assertError("a node has attributes instead of vals", "node N\nval N.y: int = 1")
        assertError("a val has no parameters", "record P { x: int }\nval P.y(): int = 1")
        assertError("a fun needs parameters", "record P { x: int }\nfun P.y: int = 1")
        assertError("a val needs a receiver", "val y: int = 1")
        assertError("is a field of", "record P { x: int }\nval P.x: int = 1")
        assertError("already", "record P { x: int }\nval P.y: int = 1\nfun P.y(): int = 2")
        // read like fields, not called
        assertError("not found", "record P { x: int }\nval P.y: int = 1\nfun f(): int = P(1).y()")
        assertError("not found", "record P { x: int }\nfun P.y(): int = 1\nfun f(): int = P(1).y")
        assertError("missing", "record P { x: int }\nval P.y: int")
    }

    @Test
    fun theStandardLibraryIsPartOfEveryProgram() {
        assertEquals(emptyList(), errors("fun f(): int = [1, 2].sum() + [3].max() + ([1] - [1]).size + [1].union([2]).size + 1.max(2) + \"a\".upper().size\n" +
            "fun g(): float = [1.5].sum()\nfun h(): List<str> = {\"k\": 1}.keys().reversed()"))
        // the program's own declarations come first, without being duplicates
        assertEquals(emptyList(), errors("fun List<int>.sum(): str = \"own\"\nfun f(): str = [1].sum()\nfun fail(m: int): int = m\nfun g(): int = fail(1)" +
            "\nfun <T> List<T>.reversed(): int = 0\nfun h(): int = [1].reversed()"))
        assertError("already", "fun List<int>.sum(): str = \"a\"\nfun List<int>.sum(): str = \"b\"")
        // the file that is compiled may import std, it changes nothing
        val dir = createTempDirectory("std").toFile()
        val main = File(dir, "main.forge")
        main.writeText("import \"std\"\nfun f(): int = [1, 2].sum()")
        val context = Context()
        Analyzer.instance(context).analyze(main.parseForge())
        assertEquals(emptyList(), Log.instance(context).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message })
    }

    @Test
    fun nodesShareTheirMostSpecificSuperType() {
        val nodes = "node Insn\nnode Push(v: int): Insn\nnode Label(name: str): Insn\nnode Jump(target: str): Insn\nnode Ref\nfor Push impl Ref\nfor Jump impl Ref\n"
        assertEquals(emptyList(), errors(nodes + """
            fun code(): List<Insn> = [Push(1), Label("end")] ++ [Jump("end")]
            fun more(xs: List<Insn>): List<Insn> = xs ++ [Push(2)]
            fun refs(): List<Ref> = [Push(1), Jump("x")]
            fun pick(b: bool): Insn = if b then Push(1) else Label("l")
        """))
        assertError("but got List<Insn>", nodes + "fun f(): List<Ref> = [Push(1), Label(\"x\")]")
    }

    @Test
    fun attributesOfInterfacesAreMembersOfTheirNodes() {
        assertEquals(emptyList(), errors("node I\nnode A(v: int): I\nsyn I.d: int = 1\nsyn I.e: int\nsyn A.e: int = this.d\nfun f(a: A): int = a.d + a.e"))
        assertEquals(emptyList(), errors("node I\nnode A(v: int)\nfor A impl I\nsyn I.d: int = 1\nfun f(a: A): int = a.d"))
    }

    @Test
    fun membersOfConstructedValues() {
        assertEquals(emptyList(), errors("node A(v: int)\nsyn A.d: int = this.v\nfun f(): int = A(1).d + A(2).v"))
        assertEquals(emptyList(), errors("record R { x: int }\nfun f(): int = R(1).x"))
    }

    @Test
    fun anUnknownTypeIsReportedAtItsName() {
        fun spans(source: String): List<Pair<Int, Int>> {
            val context = Context()
            Analyzer.instance(context).analyze(source.parseForge())
            return Log.instance(context).diagnostics.filter { "can not find 'Local'" in it.message }
                .map { it.span!!.startCol to it.span!!.endCol }
        }
        // `Local`, not the whole `Map<str, Local>`
        assertEquals(listOf(30 to 35), spans("record Scope { vars: Map<str, Local>, next: int }"))
        assertEquals(listOf(20 to 25), spans("fun f(x: (int, List<Local?>)): int = 1"))
        assertEquals(listOf(20 to 25), spans("node N(v: Map<str, (Local)>)"))
    }

    @Test
    fun aNameAtTheEndOfAStringIsNoSyntaxError() {
        // the lexer of the interpolation reads the rest of the string, `"`, too: that is no error of the expression
        val err = System.err
        val captured = java.io.ByteArrayOutputStream()
        System.setErr(java.io.PrintStream(captured, true))
        try {
            assertEquals(emptyList(), errors("fun f(s: str): str = \"a \$s\"\nfun g(s: str): str = \"\$s\" + \"\${s}\$s\""))
        } finally {
            System.setErr(err)
        }
        assertEquals("", captured.toString())
    }

    @Test
    fun importsJoinFiles() {
        val dir = createTempDirectory("forge-import").toFile()
        try {
            File(dir, "base.forge").writeText("node Expr\nnode Num(v: int): Expr\nsyn Expr.size: int = 1")
            File(dir, "lib").mkdirs()
            File(dir, "lib/more.forge").writeText("import \"../base.forge\"\nfun two(): Num = Num(2)")
            val main = File(dir, "main.forge")
            main.writeText("import \"base.forge\"\nimport \"lib/more.forge\"\nnode Neg(e: Expr): Expr\nsyn Neg.size: int = 1 + this.e.size\nfun f(): int = Neg(two()).size")
            val context = Context()
            Analyzer.instance(context).analyze(main.parseForge())
            assertEquals(emptyList(), Log.instance(context).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message })

            // a diagnostic names the file it is in
            File(dir, "bad.forge").writeText("node A(v: int)\nnode A(v: int)")
            main.writeText("import \"bad.forge\"\nfun f(): int = 1")
            val badContext = Context()
            Analyzer.instance(badContext).analyze(main.parseForge())
            assertTrue(Log.instance(badContext).diagnostics.any { it.span.toString().startsWith("bad.forge:2:") })

            main.writeText("import \"missing.forge\"")
            assertFailsWith<ImportException> { main.parseForge() }
        } finally {
            dir.deleteRecursively()
        }
    }
}
