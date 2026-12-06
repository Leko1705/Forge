import forgetest.conformance.ParseException
import forgetest.conformance.Rec
import forgetest.conformance.RBad
import forgetest.conformance.RLet
import forgetest.conformance.recovery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Error recovery (`^`, `recover`, `Lang.ruleWithErrors`), with the conformance program; the other targets match it. */
class RecoveryTest {

    @Test
    fun recoveryResults() {
        assertEquals(EXPECTED, recovery())
    }

    @Test
    fun errorNodesKeepWhatWasParsed() {
        val result = Rec.programWithErrors("let x = 1 + ;\nprint 2;", "demo.rec")
        val bad = assertIs<RBad>(result.value!!.stmts[0])
        assertEquals("x", bad.name)
        assertEquals(1, result.errors.size)
        val error = result.errors.single()
        assertEquals("demo.rec", error.span.source)
        assertEquals(1 to 13, error.span.line to error.span.column)
        assertEquals("demo.rec:1:13: " + error.message, error.toString())
        assertIs<RLet>(Rec.programWithErrors("let x = 1;").value!!.stmts[0])
    }

    @Test
    fun withoutRecoveryAPinnedMismatchIsAParseException() {
        val error = assertFailsWith<ParseException> { Rec.program("print 1;\nlet = 2;", "demo.rec") }
        assertEquals("demo.rec:2:5: expected ident, found '='", error.message)
        // after a pin, no other alternative is tried: the error is where the statement broke, not "end of input expected"
        val call = assertFailsWith<ParseException> { Rec.program("print f(1 2);") }
        assertEquals("1:11: expected '+' or '-' or ',' or ')', found '2'", call.message)
    }

    @Test
    fun anInputThatCanNotBeRecoveredHasNoValue() {
        val result = Rec.strictWithErrors("a c")
        assertNull(result.value)
        assertEquals(listOf("expected 'b', found 'c'"), result.errors.map { it.message })
    }

    @Test
    fun diagnosticsResults() {
        assertEquals(DIAGNOSTICS, forgetest.conformance.diagnostics())
    }

    companion object {
        val DIAGNOSTICS: List<String> = listOf(
            "1:1: warning: short name 'a'\nlet a = 1;\n^^^^^^^^^^",
            "2:1: info: a print\nprint zz;\n^^^^^^^^^",
            "2:7: error[E001]: unknown name 'zz'\nprint zz;\n      ^^",
            "3:5: error: expected ident, found '='\nlet = 2;\n    ^",
            "4:1: warning[W1]: a loop\nwhile 1 do\n^^^^^^^^^^\n  4:7: note: its condition",
            "5:2: info: a print\n\tprint zz; end\n\t^^^^^^^^^",
            "5:8: error[E001]: unknown name 'zz'\n\tprint zz; end\n\t      ^^",
            "1:1: warning[W1]: a loop\n  1:7: note: its condition remove it",
            "true info: a print,error[E001]: unknown name 'zz'",
        )

        val EXPECTED: List<String> = listOf(
            "bad x,print ?,bad y,print (y+1),while x [bad -,print x] | 1:13+1 expected /\\d+/ or ident, found ';',2:12+1 expected /\\d+/ or ident, found ')',4:1+5 expected '+' or '-' or ';', found 'print',5:16+1 expected ident, found '='",
            "print 1,print 2 | ",
            "print 1 | 1:10+1 expected 'let' or 'print' or 'while' or end of input, found ')'",
            "bad - | 1:20+0 expected 'let' or 'print' or 'while' or 'end', found end of input",
            "bad - | 1:4+0 expected ident, found end of input",
            "raw a=b; | ",
            "bad pair? | 1:3+1 expected /\\d+/, found 'b'",
            "none | 1:3+1 expected 'b', found 'c'",
            "none | 1:3+1 expected /\\d+/, found 'b'",
            "bad block | 1:7+1 expected /\\d+/, found 'x'",
            "expected /\\d+/,ident",
            "packet 7 -1 expected 0xBB, found 0x02 @16",
            "strict let a = (f(1,2)+3),while a [print a]",
        )
    }
}
