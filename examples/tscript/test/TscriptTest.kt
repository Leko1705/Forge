package tscript

import kotlin.String
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class TscriptTest {

    private fun ok(source: String): Compiled {
        val result = compile(source)
        val errors = result.diagnostics.filter { it.severity == Severity.ERROR }
        assertTrue(errors.isEmpty(), "unexpected errors: ${errors.map { it.repr() }}")
        assertNotNull(result.bytes)
        return result
    }

    private fun errors(source: String): List<String> =
        compile(source).diagnostics.filter { it.severity == Severity.ERROR }.map { it.message }

    @Test
    fun header() {
        val bytes = ok("module a.b;\nvar x = 1;\nconst y = 2;\nprint(x + y);").bytes!!
        assertEquals(listOf(0x0D, 0x0E, 0x0A, 0x0D), bytes.take(4))
        // module name, minor 1, major 2, entry point 0, two globals: x (mutable), y (constant)
        val name = "a.b".toByteArray().map { it.toInt() } + 0
        assertEquals(name + listOf(1, 2, 0, 0, 0, 2), bytes.subList(4, 4 + name.size + 6))
    }

    @Test
    fun globalsAndLocals() {
        val listing = ok("""
            module m;
            function f(a, b) { var c = a + b; return c; }
            var g = f(1, 2);
            for var i in 0:3 do print(i);
        """.trimIndent()).listing!!
        // the parameters are stored from the stack, `c` is the next register; the top level uses globals
        assertTrue("STORE_LOCAL 0\n" in listing && "STORE_LOCAL 1\n" in listing && "STORE_LOCAL 2\n" in listing, listing)
        assertTrue("LOAD_VIRTUAL 1\n" in listing && "STORE_GLOBAL 0\n" in listing && "STORE_GLOBAL 1\n" in listing, listing)
        assertTrue("GET_ITR" in listing && "BRANCH_ITR" in listing && "ITR_NEXT" in listing, listing)
    }

    @Test
    fun breakLeavesTheIterator() {
        val listing = ok("module m;\nfor var x in [1] do for var y in [2] do break;").listing!!
        // the inner iterator is popped before the jump out of the inner loop
        assertTrue(Regex("POP\n\\s*\\d+: GOTO").containsMatchIn(listing), listing)
    }

    @Test
    fun classes() {
        val listing = ok("""
            module m;
            class A {
                public:
                var x = 1;
                static var count = 0;
                constructor(v) { x = v; count = count + 1; }
                function get() { return this.x; }
            }
            class B: A { public: constructor(): super(5) {} }
            print(B().get());
        """.trimIndent()).listing!!
        assertTrue("A@constructor" in listing && "A.get" in listing && "A@static" in listing, listing)
        assertTrue("CALL_SUPER 1" in listing && "LOAD_INTERNAL 0" in listing && "LOAD_STATIC count" in listing, listing)
    }

    @Test
    fun syntaxErrorsThrow() {
        assertFailsWith<ParseException> { compile("module m;\nvar = 3;") }
    }

    @Test
    fun diagnostics() {
        assertEquals(listOf("can not find 'nope'"), errors("module m;\nprint(nope);"))
        assertEquals(listOf("can not assign to the constant 'c'"), errors("module m;\nconst c = 1;\nc = 2;"))
        assertEquals(listOf("can not break out of a loop or switch"), errors("module m;\nbreak;"))
        assertEquals(listOf("can not apply '+' on Integer and Boolean"), errors("module m;\nprint(1 + true);"))
        assertEquals(listOf("can not find class 'Missing'"), errors("module m;\nclass A: Missing { }"))
        assertEquals(listOf("'x' already defined", "'x' already defined"), errors("module m;\nfunction f(x, x) { }"))
        assertTrue(errors("module m;\nclass A { public: function f() { return 1; } }\nvar a = A();\nprint(a.f());").isEmpty())
    }

    @Test
    fun noBytesWithErrors() {
        val result = compile("module m;\nprint(nope);")
        assertNull(result.bytes)
    }

    @Test
    fun reals() {
        val bytes = ok("module m;\nprint(2.5);").bytes!!
        // the double 2.5 is 0x4004000000000000, after the tag 1 of a REAL pool entry
        val expected = listOf(1, 0x40, 0x04, 0, 0, 0, 0, 0, 0)
        assertTrue(bytes.windowed(expected.size).any { it == expected })
    }

    @Test
    fun limits() {
        val many = (0 until 130).joinToString("\n") { "var v$it = $it;" }
        assertTrue(errors("module m;\n$many").any { "128 global names" in it })
    }
}
