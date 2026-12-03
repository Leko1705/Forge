package tscript

import java.io.File
import kotlin.String
import kotlin.Int
import kotlin.Array
import kotlin.system.exitProcess

private const val USAGE = "usage: tscriptc <file.tscript> [-d <dir>] [--listing]"

// tscript.forge declares nodes named String, Int and Array: the imports above make the Kotlin types win here

/** The bits of the IEEE 754 double of a Real literal, for the constant pool (an `ext fun` of tscript.forge). */
fun String.realBits(): Long = java.lang.Double.doubleToLongBits(this.toDouble())

/**
 * The TScript compiler: `tscriptc test.tscript -d out` writes `out/<module>.tscriptc`, which the Tscript9 VM runs
 * with `tscript -m <module> -r out`. `--listing` prints the instructions of every function.
 */
fun main(args: Array<String>) {
    var input: File? = null
    var outDir = File(".")
    var listing = false
    var i = 0
    while (i < args.size) {
        when (val arg = args[i]) {
            "-d" -> outDir = File(args.getOrNull(++i) ?: fail(USAGE))
            "--listing" -> listing = true
            else -> if (arg.startsWith("-") || input != null) fail(USAGE) else input = File(arg)
        }
        i++
    }
    val file = input ?: fail(USAGE)
    if (!file.isFile) fail("tscriptc: can not read $file")

    val result = try {
        compile(file.readText())
    } catch (e: ParseException) {
        fail("${file.path}:${e.message}")
    }
    for (d in result.diagnostics) {
        val kind = if (d.severity == Severity.ERROR) "error" else "warning"
        System.err.println("${file.path}:${d.line}:${d.column}: $kind: ${d.message}")
    }
    val bytes = result.bytes ?: exitProcess(1)
    if (listing) println(result.listing)

    // the VM finds a module a.b at <root>/a/b.tscriptc
    val module = moduleName(bytes).ifEmpty { file.nameWithoutExtension }
    val out = File(outDir, module.replace('.', File.separatorChar) + ".tscriptc")
    out.parentFile?.mkdirs()
    out.writeBytes(ByteArray(bytes.size) { bytes[it].toByte() })
    println("wrote ${out.path}: ${bytes.size} bytes")
}

/** The module name in the header of a .tscriptc file: after the magic number, up to the null terminator. */
private fun moduleName(bytes: List<Int>): String =
    String(ByteArray(bytes.drop(4).takeWhile { it != 0 }.size) { bytes[4 + it].toByte() }, Charsets.UTF_8)

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}
