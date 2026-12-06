package com.leko.forge.attr

import com.leko.forge.model.*
import com.leko.forge.types.*

/**
 * The builtin types, which the runtimes of the targets define:
 *
 * - `Vertex`: interface node implemented by every node, and by the synthetic and exit vertices of flows.
 *   Attributes can be declared on it, e.g. `syn Vertex.uses: List<str> = []`
 * - `Edge(from: Vertex, to: Vertex, label: str?)`: a record
 * - `Graph`: a directed graph with the fields `entry`, `vertices`, `edges` and `root`
 * - `Span(source, line, column, offset, length, text)`: where a parser read a node
 * - `ParseError(message, span, expected)`: a syntax error a parser recovered from (`recover`)
 * - `ParseResult<T>(value, errors)`: what `Lang.ruleWithErrors(src)` returns
 *
 * Every function is declared in Forge: those of these types (`Graph.succ(v)`, `graphOf(entry, edges)`,
 * `spanOf(node)`) and the other builtin functions (`str.upper()`, `fail(message)`, ...) are `ext fun`s of the
 * standard library, std.forge.
 */
object Builtins {

    fun enter(symTab: SymTab, typeMap: TypeMap) {
        val vertexType = ComplexType(VERTEX)
        val vertex = InterfaceNodeSymbol(VERTEX, mutableListOf(), builtinSpan)
        symTab[vertex.type] = vertex

        val edge = RecordSymbol(
            EDGE,
            listOf(
                field("from", vertexType),
                field("to", vertexType),
                field("label", OptionalType(StrType)),
            ),
            builtinSpan,
        )
        symTab[edge.type] = edge
        val edgeType = edge.type

        val graph = RecordSymbol(
            GRAPH,
            listOf(
                field("entry", vertexType),
                field("vertices", ListType(vertexType)),
                field("edges", ListType(edgeType)),
                field("root", OptionalType(vertexType)),
            ),
            builtinSpan,
            opaque = true,
        )
        symTab[graph.type] = graph

        val span = RecordSymbol(
            SPAN,
            listOf(
                field("source", OptionalType(StrType)),
                field("line", IntType),
                field("column", IntType),
                field("offset", IntType),
                field("length", IntType),
                field("text", StrType),
            ),
            builtinSpan,
        )
        symTab[span.type] = span

        val parseError = RecordSymbol(
            PARSE_ERROR,
            listOf(
                field("message", StrType),
                field("span", span.type),
                field("expected", ListType(StrType)),
            ),
            builtinSpan,
        )
        symTab[parseError.type] = parseError

        val parseResult = RecordSymbol(
            PARSE_RESULT,
            listOf(
                field("value", OptionalType(TypeVar("T"))),
                field("errors", ListType(parseError.type)),
            ),
            builtinSpan,
            type = ComplexType(PARSE_RESULT, listOf(TypeVar("T"))),
            opaque = true,
            typeParams = listOf("T"),
        )
        symTab[parseResult.type] = parseResult
    }

    private fun field(name: String, type: Type) = VarSymbol(name, type, null, VarSymbol.VarKind.RECORD_FIELD)

    fun isBuiltin(sym: Symbol): Boolean = sym.span === builtinSpan
}
