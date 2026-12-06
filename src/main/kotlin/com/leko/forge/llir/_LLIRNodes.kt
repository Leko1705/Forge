package com.leko.forge.llir

import com.leko.forge.types.*

// ============================================================
// Module
// ============================================================

class LLIRModule(
    val sourceName: String?,
    val records: List<Record>,
    val enums: List<LLIREnum>,
    val nodes: List<Node>,
    val functions: List<Function>,
    /** global `inh` declarations (name -> declaration incl. init value) */
    val inherited: Map<String, InhAttribute>,
    val parsers: List<ParserDecl> = emptyList(),
    val ports: List<Port> = emptyList(),
    val graphs: List<FlowGraphDecl> = emptyList(),
    /** What the compiled file itself declares (not the files it imports); the optimizer keeps all of it. */
    val main: MainDeclarations = MainDeclarations(),
) {
    fun copy(
        functions: List<Function> = this.functions,
        inherited: Map<String, InhAttribute> = this.inherited,
        parsers: List<ParserDecl> = this.parsers,
        graphs: List<FlowGraphDecl> = this.graphs,
        main: MainDeclarations = this.main,
    ) = LLIRModule(sourceName, records, enums, nodes, functions, inherited, parsers, ports, graphs, main)
}

/** Declarations of the compiled file: functions, attribute names, graph and parser names. */
class MainDeclarations {
    val functions: MutableSet<Function> = mutableSetOf()
    val attributes: MutableSet<String> = mutableSetOf()
    val graphs: MutableSet<String> = mutableSetOf()
    val parsers: MutableSet<String> = mutableSetOf()
}

// ============================================================
// Structures. Plain classes ON PURPOSE: declarations are referenced from
// Value trees (e.g. a recursive syn contains an access to itself), so they need
// identity equality/hash. A data class would recurse forever.
// ============================================================

sealed interface Struct { val name: String }

sealed interface Container {
    val name: String
    val fields: Map<String, Type>
}

class Record(override val name: String, val typeParams: List<String> = emptyList()) : Struct, Container {
    override val fields: MutableMap<String, Type> = linkedMapOf()
    /** provided by the runtime of the target (`Edge`, `Graph`) */
    var isBuiltin: Boolean = false
}

class LLIREnum(override val name: String, val typeParams: List<String> = emptyList()) : Struct {
    val items: MutableList<EnumItem> = mutableListOf()
}

class EnumItem(val enumName: String, val itemName: String) : Container {
    override val name: String get() = itemName
    override val fields: MutableMap<String, Type> = linkedMapOf()
}

class Node(override val name: String) : Struct, Container {
    override val fields: MutableMap<String, Type> = linkedMapOf()
    val parents: MutableList<Node> = mutableListOf()
    var isInterface: Boolean = false
    /** provided by the language itself (`Vertex`) */
    var isBuiltin: Boolean = false

    val synthetics: MutableMap<String, SynAttribute> = linkedMapOf()
    val collections: MutableMap<String, CollAttribute> = linkedMapOf()
    val circulars: MutableMap<String, CircularAttribute> = linkedMapOf()
    /** attrName -> how THIS node hands inherited values down to its children */
    val inhEquations: MutableMap<String, InhEquation> = linkedMapOf()

    val isConcrete: Boolean get() = !isInterface

    fun ancestors(): Set<Node> {
        val seen = linkedSetOf<Node>()
        fun walk(n: Node) { for (p in n.parents) if (seen.add(p)) walk(p) }
        walk(this)
        return seen
    }

    fun inheritsSyn(attr: String): Boolean = ancestors().any { attr in it.synthetics }

    /** Whether a supertype declares the attribute [attr] (syn or circular), so this node overrides it. */
    fun inheritsAttribute(attr: String): Boolean = ancestors().any { attr in it.synthetics || attr in it.circulars }

    fun isSubtypeOf(other: Node): Boolean = this === other || other in ancestors()
}

class Function(
    val receiver: Type?,
    val name: String,
    val parameters: List<Parameter>,
    val returnType: Type,
    /** Type parameters of a generic function; its types contain them as [TypeVar]s. */
    val typeParams: List<String> = emptyList(),
    /** The bounds of type parameters that are types (`fun <T: Expr>`); traits are passed as parameters. */
    val typeBounds: Map<String, List<Type>> = emptyMap(),
) {
    var body: Value? = null
}

// ============================================================
// Attributes (identity-equal declarations, created on first reference OR definition)
// ============================================================

sealed class Attribute {
    abstract val name: String
    abstract val type: Type
}

/** `syn Node.x: T [= body]`. body == null means abstract (declared on an interface). */
class SynAttribute(val owner: Node, override val name: String, override val type: Type) : Attribute() {
    var body: Value? = null
}

/** `inh x: T = init` (global). */
class InhAttribute(override val name: String, override val type: Type) : Attribute() {
    lateinit var init: Value
}

/** `circular(init) Node.x: T = body`: computed as a fixpoint starting at `init`. */
class CircularAttribute(val owner: Node, override val name: String, override val type: Type) : Attribute() {
    lateinit var init: Value
    lateinit var body: Value
}

/** `coll Node.x: T = init` */
class CollAttribute(val owner: Node, override val name: String, override val type: Type) : Attribute() {
    lateinit var init: Value
    val contributions: MutableList<Contribution> = mutableListOf()
}

/** `contrib Source -> target.coll as alias = value` */
class Contribution(
    val id: Int,
    val source: Node,
    val coll: CollAttribute,
    /** evaluated with `this` == the contributing node; must resolve to the collecting node */
    val target: Value,
    /** the fold-so-far, bound to the user's alias name */
    val alias: String,
    val value: Value,
)

/** `inh Node.attr { delegates }` */
class InhEquation(val attrName: String, val delegates: List<InhDelegate>)

/**
 * `field <- value`            key == null
 * `field[keyExpr] <- value`   key != null; `binder` is the index variable the key introduces (if any)
 *
 * [child] reads the children the equation is for, with `this` the node: a field ([AccessNodeField]) or a child
 * syn ([AccessNodeAttr]); a list of children if [key] is given. (A map of children is lowered to the list of
 * its values, with the key bound from the index.)
 */
class InhDelegate(
    val field: String,
    val key: Value?,
    val binder: LocalRef?,
    val value: Value,
    val child: Value,
)

// ============================================================
// Parsers
// ============================================================

/** `parser P [binary] [skip '..'] [keywords '..' ..]` with its rules. */
class ParserDecl(val name: String, val binary: Boolean, val skip: String?, val keywords: List<String>) {
    val rules: MutableMap<String, GrammarRule> = linkedMapOf()
}

/**
 * A rule. An abstract rule (`rule P.expr: Expr`) consists of the alternatives and operators defined for it
 * by the rules with the same name; any other rule has exactly one alternative.
 */
class GrammarRule(val name: String, val type: Type, val isAbstract: Boolean) {
    val alternatives: MutableList<GrammarAlternative> = mutableListOf()

    /** Of an abstract rule: what it becomes when one of its alternatives fails after a pin. */
    var recovery: GrammarRecovery? = null

    /** The recoveries of the rule and of its alternatives. */
    val recoveries: List<GrammarRecovery> get() = listOfNotNull(recovery) + alternatives.mapNotNull { it.recovery }
}

enum class OperatorKind { PREFIX, INFIX_LEFT, INFIX_RIGHT, POSTFIX }

/** `rule P.r: T [@op(precedence)] -> option | option` */
class GrammarAlternative(
    val operator: OperatorKind?,
    val precedence: Int,
    val options: List<GrammarOption>,
    val recovery: GrammarRecovery? = null,
)

/**
 * `recover while !cond then then { producer }`: after a mismatch behind a pin, the parser records the error, skips
 * input while [cond] matches (does not match, if [negate]), parses [then] and returns the [producer]'s value. The
 * producer sees `error` and the [labels] of the option, as optional values.
 */
class GrammarRecovery(
    val cond: GExpr,
    val negate: Boolean,
    val then: GExpr?,
    val producer: Value,
    val labels: List<Pair<String, Type>>,
)

/** `body { producer }`; [labels] are the names bound in [body]. */
class GrammarOption(val body: GExpr, val producer: Value?, val labels: List<Pair<String, Type>>)

/** A parsing expression. */
sealed interface GExpr

/** A regular expression; [literal] is its text if it only matches that text (`'fun'`, `'\+'`). */
data class GTerminal(val regex: String, val literal: String?, val name: String?) : GExpr

/** An exact bit pattern of a binary parser; [bits] are `0`s and `1`s. */
data class GBits(val bits: String, val description: String) : GExpr

/** `@u1`, `@uint(n)`, ... */
data class GPrimitive(val name: String, val argument: Value?) : GExpr

enum class NonterminalRole { RULE, LEFT, OPERAND }

/** Another rule; in operators, the rule itself as [NonterminalRole.LEFT] operand or as [NonterminalRole.OPERAND]. */
data class GNonterminal(val rule: String, val role: NonterminalRole) : GExpr

enum class RepeatKind { OPTIONAL, MANY, SOME, COUNT }

data class GRepeat(val expr: GExpr, val kind: RepeatKind, val count: Value?) : GExpr

/** `&x` (`negate == false`) and `!x`: lookahead, consumes nothing. */
data class GPredicate(val expr: GExpr, val negate: Boolean) : GExpr

/** `a | b`: the first one that matches. */
data class GChoice(val alternatives: List<GExpr>) : GExpr

/**
 * A sequence. Its value is the item at [valueIndex], or with [valueIndex] -1 the list of all items
 * (terminals), or `null` for none (a producer gives the value).
 */
data class GSequence(val items: List<GItem>, val valueIndex: Int?, val pin: Int? = null) : GExpr {
    /** Whether the item at [index] is after the pin (`^`): a mismatch of it is an error. */
    fun pinned(index: Int): Boolean = pin != null && index >= pin
}

data class GItem(val label: String?, val expr: GExpr)

// ============================================================
// Flows and graphs
// ============================================================

/** `port name` / `inh port name` */
class Port(val name: String, val inherited: Boolean) {
    val isNext: Boolean get() = name == "next"
}

/** `graph name: Root` with its flows */
class FlowGraphDecl(val name: String, val root: Node) {
    val flows: MutableList<FlowRule> = mutableListOf()
}

/** `flow graph: Node(binders) { body }`; binders are (local name, field name) */
class FlowRule(val node: Node, val binders: List<Pair<String, String>>, val body: List<FlowStmt>)

sealed interface FlowStmt
data class FlowEntry(val target: Value) : FlowStmt
data class FlowConnect(val source: Value, val target: Value, val label: Value?) : FlowStmt
data class FlowVertex(val name: String, val label: Value?) : FlowStmt
data class FlowSequence(val items: Value) : FlowStmt
data class FlowIf(val cond: Value, val then: List<FlowStmt>, val alt: List<FlowStmt>) : FlowStmt
data class FlowFor(val name: String, val iterable: Value, val body: List<FlowStmt>) : FlowStmt

// ============================================================
// Values
// ============================================================

sealed interface Value { val type: Type }

// ---- literals & references ----
data class IntValue(val value: Int) : Value { override val type: Type get() = IntType }
data class LongValue(val value: Long) : Value { override val type: Type get() = LongType }
data class FloatValue(val value: Float) : Value { override val type: Type get() = FloatType }
data class BoolValue(val value: Boolean) : Value { override val type: Type get() = BoolType }
data class StringValue(val value: String) : Value { override val type: Type get() = StrType }
data object NullValue : Value { override val type: Type get() = NullType }

data class Parameter(val name: String, override val type: Type) : Value
/** a local variable: match bindings, comprehension variables, contribution aliases, flow binders, ... */
data class LocalRef(val name: String, override val type: Type) : Value
data class This(override val type: Type) : Value
/** the value an `inh` equation receives from the parent (bare name inside inh bodies) */
data class AccessParentInhAttr(val name: String, override val type: Type) : Value

data class ListLiteral(val list: List<Value>, override val type: Type) : Value
data class MapLiteral(val entries: List<Pair<Value, Value>>, override val type: Type) : Value

// ---- construction & calls ----
data class Call(val target: Function, val receiver: Value?, val args: List<Value>) : Value {
    override val type: Type get() = target.returnType
}
/** [type] has the type arguments of a generic record. */
data class CreateRecord(val target: Record, val args: List<Value>, override val type: Type = ComplexType(target.name)) : Value
/** [type] has the type arguments of a generic enum. */
data class CreateEnum(val target: EnumItem, val args: List<Value>, override val type: Type = ComplexType(target.enumName)) : Value
data class CreateNode(val target: Node, val args: List<Value>) : Value {
    override val type: Type get() = ComplexType(target.name)
}

// ---- access ----
data class AccessRecordField(val target: Record, val accessed: Value, val name: String, override val type: Type) : Value
data class AccessNodeField(val target: Node, val accessed: Value, val name: String, override val type: Type) : Value
/** syn / inh / coll attribute of a node */
data class AccessNodeAttr(val receiver: Value, val name: String, override val type: Type) : Value
data class AccessListContainer(val container: Value, val key: Value, override val type: Type) : Value
data class AccessMapContainer(val container: Value, val key: Value, override val type: Type) : Value

// ---- conversions ----
data class Int2Float(val value: Value) : Value { override val type: Type get() = FloatType }
data class Float2Int(val value: Value) : Value { override val type: Type get() = IntType }
data class Int2Long(val value: Value) : Value { override val type: Type get() = LongType }
/** The low 32 bits. */
data class Long2Int(val value: Value) : Value { override val type: Type get() = IntType }
data class Long2Float(val value: Value) : Value { override val type: Type get() = FloatType }
/** Towards zero; saturated at the bounds of a long, `NaN` is 0 (as Kotlin's `toLong`). */
data class Float2Long(val value: Value) : Value { override val type: Type get() = LongType }
data class Cast(val value: Value, override val type: Type) : Value
data class IsInstanceOf(val value: Value, val target: Type) : Value { override val type: Type get() = BoolType }

// ---- unary ----
/** Of an int or, of a long operand, a long (as the other int operations). */
data class NegateInt(val value: Value) : Value { override val type: Type get() = if (value.type == LongType) LongType else IntType }
data class NegateFloat(val value: Value) : Value { override val type: Type get() = FloatType }
data class InvertBool(val value: Value) : Value { override val type: Type get() = BoolType }
data class InvertInt(val value: Value) : Value { override val type: Type get() = if (value.type == LongType) LongType else IntType }
data class IsNull(val checked: Value) : Value { override val type: Type get() = BoolType }
/** `x!!` */
data class NotNull(val value: Value, override val type: Type) : Value
/** `a ?: b` (single evaluation of `a`, unlike lowering to IfElse(IsNull(a), b, a)) */
data class Elvis(val value: Value, val alt: Value, override val type: Type) : Value

// ---- binary ----
sealed interface BinaryValue : Value {
    val lhs: Value
    val rhs: Value
}
/** Of two ints, or of two longs (a shift: of a long and an int); the type is the one of the left operand. */
sealed class IntBinary : BinaryValue { override val type: Type get() = if (lhs.type == LongType) LongType else IntType }
sealed class FloatBinary : BinaryValue { override val type: Type get() = FloatType }
sealed class BoolBinary : BinaryValue { override val type: Type get() = BoolType }
sealed class SameTypeBinary : BinaryValue { override val type: Type get() = lhs.type }

data class MulInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class DivInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class ModInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class AddInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class SubInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class AndInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class OrInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class XorInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class IAnd(override val lhs: Value, override val rhs: Value) : IntBinary()
data class ShlInt(override val lhs: Value, override val rhs: Value) : IntBinary()
/** `>>`: arithmetic (the sign is kept) */
data class ShrInt(override val lhs: Value, override val rhs: Value) : IntBinary()
/** `>>>`: logical (zeros come in) */
data class UshrInt(override val lhs: Value, override val rhs: Value) : IntBinary()
data class IOr(override val lhs: Value, override val rhs: Value) : IntBinary()

data class MulFloat(override val lhs: Value, override val rhs: Value) : FloatBinary()
data class DivFloat(override val lhs: Value, override val rhs: Value) : FloatBinary()
data class AddFloat(override val lhs: Value, override val rhs: Value) : FloatBinary()
data class SubFloat(override val lhs: Value, override val rhs: Value) : FloatBinary()

data class LtInt(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class LtFloat(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class GtInt(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class GtFloat(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class GeqInt(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class GeqFloat(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class LeqInt(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class LeqFloat(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class AndBool(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class OrBool(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class XorBool(override val lhs: Value, override val rhs: Value) : BoolBinary()

data class IntEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class FloatEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class BoolEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class StringEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class ListEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class MapEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class SetEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class EnumEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class RecordEquals(override val lhs: Value, override val rhs: Value) : BoolBinary()
data class NodeEquals(
    override val lhs: Value, val lhsIsConcrete: Boolean,
    override val rhs: Value, val rhsIsConcrete: Boolean,
) : BoolBinary()

data class ConcatStr(override val lhs: Value, override val rhs: Value) : SameTypeBinary()
data class MergeLists(override val lhs: Value, override val rhs: Value) : SameTypeBinary()
data class MergeMaps(override val lhs: Value, override val rhs: Value) : SameTypeBinary()

// ---- collections ----
data class InList(val list: Value, val element: Value) : Value { override val type: Type get() = BoolType }
data class InMapKeys(val map: Value, val key: Value) : Value { override val type: Type get() = BoolType }
data class AppendListItem(val list: Value, val element: Value) : Value { override val type: Type get() = list.type }
data class AppendAllListItems(val list: Value, val elements: Value) : Value { override val type: Type get() = list.type }
data class PutMapItem(val map: Value, val key: Value, val value: Value) : Value { override val type: Type get() = map.type }
data class PutAllMapItems(val map: Value, val elements: Value) : Value { override val type: Type get() = map.type }

// ---- builtins ----
/**
 * An operation every runtime implements. [name] is one of
 * - methods: `int.str`, `long.str`, `float.str`, `str.toInt`, `str.toFloat`, `str.doubleBits`, `str.indexOf`, `str.startsWith`,
 *   `str.endsWith`, `str.replace`, `str.upper`, `str.lower`, `str.trim`, `str.split`, `str.code`, `str.utf8`,
 *   `str.unescape`, `List.indexOf`, `List.reversed`, `List.toSet`, `List.join`, `Map.keys`, `Map.values`,
 *   `Map.remove`, `Set.toList`, `Set.remove`, and the functions `char` and `fail` (stops with an error)
 * - operators: `str.get` (`s[i]`), `str.slice` and `List.slice` (`x[a:b]`; an omitted bound is [NullValue]),
 *   `str.contains` (`t in s`), `range` (`[a:b]`), `Set.of` (a set literal), `Set.contains`, `Set.union` (`++`)
 * - `node.adopt` (receiver: a node, args: a value and a bool): the value of a child syn becomes a child of the
 *   node. The nodes in it (it is a node, `null`, a list of nodes or a map with nodes as values) that already have
 *   a parent are copied (deep), the others get the node as their parent; the value with the copies is the result.
 *   With `true` (the tree a node forwards to) the nodes of the trees without a span get the one of the node.
 *
 * Indexes and slice bounds below 0 count from the end; slice bounds are clamped to the list.
 */
data class Builtin(val name: String, val receiver: Value?, val args: List<Value>, override val type: Type) : Value

// ---- control ----
data class IfElse(val cond: Value, val then: Value, val alt: Value, override val type: Type) : Value
data class Panic(val message: String) : Value { override val type: Type get() = ArbitraryType }


// ---- local bindings, functions as values, tuples ----
/** `body where name = value`: [value] is computed once, then [body] with [name] bound to it. */
data class Let(val name: String, val value: Value, val body: Value, val valueType: Type = value.type) : Value { override val type: Type get() = body.type }
/** `{ a, b -> body }`: a function value; it sees the variables, parameters and `this` where it is written. */
data class Lambda(val params: List<LocalRef>, val body: Value, override val type: FunctionType) : Value
/** Calls the function value [function]. */
data class CallValue(val function: Value, val args: List<Value>, override val type: Type) : Value
data class TupleLiteral(val elems: List<Value>, override val type: TupleType) : Value
/** `t.0`: the element [index] of a tuple. */
data class TupleGet(val tuple: Value, val index: Int, override val type: Type) : Value

// ---- flows & graphs ----
data class PortValue(val port: Port) : Value { override val type: Type get() = PortType }
data class PortRefValue(val port: Port, val child: Value) : Value { override val type: Type get() = PortRefType }
data class BoundCheck(val port: Value) : Value { override val type: Type get() = BoolType }
data class FlowGraphRef(val graph: FlowGraphDecl) : Value {
    override val type: Type get() = FlowGraphType(graph.name, graph.root.name)
}

// ---- match ----
sealed interface MatchPattern
data object WildcardPattern : MatchPattern
data class BindPattern(val variable: LocalRef) : MatchPattern
data class ValuePattern(val value: Value) : MatchPattern
/** [fieldTypes] are the types of the fields of the matched item (of the type arguments of a generic enum). */
data class ConstructorPattern(val item: EnumItem, val args: List<MatchPattern>, val fieldTypes: List<Type> = item.fields.values.toList()) : MatchPattern
/** `(a, b)`: a tuple of [elements] (their types: [types]). */
data class TuplePattern(val elements: List<MatchPattern>, val types: List<Type>) : MatchPattern
data class ListPattern(val elements: List<MatchPattern>) : MatchPattern
data class SplitPattern(val head: MatchPattern, val tail: MatchPattern) : MatchPattern

data class MatchCase(val pattern: MatchPattern, val guard: Value?, val body: Value)
data class Match(val scrutinee: Value, val cases: List<MatchCase>, val alt: Value?, override val type: Type) : Value