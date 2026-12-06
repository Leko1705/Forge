package com.leko.forge.analysis

import ForgeParser
import com.leko.forge.attr.SymTab
import com.leko.forge.attr.TypeMap
import com.leko.forge.attr.symbol
import com.leko.forge.model.span
import com.leko.forge.context.Context
import com.leko.forge.model.*
import com.leko.forge.model.CollSymbol
import com.leko.forge.model.FunctionSymbol
import com.leko.forge.model.Symbol
import com.leko.forge.model.SynSymbol
import com.leko.forge.util.Log
import org.antlr.v4.runtime.tree.ParseTree


class Dependency private constructor(context: Context) {

    companion object {
        fun instance(context: Context): Dependency =
            context.getServices(Dependency::class) { Dependency(context) }
    }

    private val symTab = SymTab.instance(context)

    private val typeMap = TypeMap.instance(context)

    private val log = Log.instance(context)

    private val chk = Check.instance(context)

    private val matchCoverage = MatchCoverage.instance(context)

    private val nullability = Nullability.instance(context)

    /**
     * The syn attributes of interfaces that concrete nodes do not implement, in the order they are reported; for
     * the editors, which offer to implement them.
     */
    val unimplemented = mutableListOf<Pair<ConcreteNodeSymbol, SynSymbol>>()

    fun check(root: ForgeParser.RootContext) {
        checkAllInterfaceSynsAreImplemented()
        checkForwards(root)
        checkCyclicDependencies(root)
        matchCoverage.check(root)
        nullability.check(root)
    }

    private fun checkAllInterfaceSynsAreImplemented() {
        for (concreteNode in symTab.concreteNodes.values) {
            val parents = typeMap.allParentsOf(concreteNode)
            // equations: on the node itself, or a default on one of its interfaces (also circular ones)
            val implementations = (listOf(concreteNode) + parents).flatMap { owner ->
                typeMap.nodeAttributes[owner].orEmpty().filter { (it is SynSymbol && it.hasBody) || it is CircularSymbol }
            }
            // a node with `by` has the attributes of the interface it forwards (and of its interfaces) from the tree
            val forwarded = forwardedInterfaces(concreteNode)
            for (parent in parents) {
                val ifaceSyns = typeMap.nodeAttributes[parent]?.filterIsInstance<SynSymbol>()?.filter { it.isDefinition } ?: emptyList()
                for (decl in ifaceSyns) {
                    val found = implementations.find { decl.name == it.name }
                    if (found == null && parent in forwarded) continue
                    if (found == null) {
                        unimplemented += concreteNode to decl
                        log.diag(
                            missingSynAttributeImplementationFor(
                                decl.span,
                                concreteNode.name,
                                "${parent.name}.${decl.name}"
                            )
                        )
                    }
                    else {
                        chk.checkAssignable(decl.type, found.type)
                    }
                }
            }
        }
    }


    /** The interfaces whose attributes [node] forwards: the one after `by` and its interfaces. */
    private fun forwardedInterfaces(node: NodeSymbol): Set<InterfaceNodeSymbol> {
        val forward = typeMap.nodeAttributes[node].orEmpty().filterIsInstance<SynSymbol>().find { it.forwards != null } ?: return emptySet()
        return typeMap.allParentsOf(forward.forwards!!) + forward.forwards
    }

    /** Whether [node] gets the attribute [name] from the tree it forwards to: it has no equation of its own for it. */
    private fun isForwarded(node: NodeSymbol, name: String): Boolean {
        val forwarded = forwardedInterfaces(node)
        if (forwarded.isEmpty()) return false
        val own = typeMap.nodeAttributes[node].orEmpty().any { it.name == name && ((it is SynSymbol && it.hasBody) || it is CircularSymbol) }
        return !own && forwarded.any { iface -> typeMap.nodeAttributes[iface].orEmpty().any { it.name == name } }
    }

    /**
     * The tree a node forwards to can not be computed from the attributes the node gets from it:
     * `node N(...): Stmt by f(this.code)` with `code` forwarded never ends.
     */
    private fun checkForwards(root: ForgeParser.RootContext) {
        val forwardings = root.nodeDef().mapNotNull { it.forwarding() } + root.nodeInterfaceImpl().mapNotNull { it.forwarding() }
        for (forwarding in forwardings) {
            val sym = forwarding.symbol ?: continue
            fun visit(t: ParseTree) {
                val (name, span) = when (t) {
                    is ForgeParser.FieldAccessContext -> if (t.receiver is ForgeParser.ThisExprContext && t.symbol is NodeBoundAttributeSymbol) t.name.text to t.name.span else null to null
                    is ForgeParser.IdentifierContext -> if (t.symbol is NodeBoundAttributeSymbol) t.text to t.span else null to null
                    else -> null to null
                }
                if (name != null && (name == FORWARD || isForwarded(sym.owner, name))) {
                    log.diag(invalidForwarding(span, "the tree '${sym.owner.name}' forwards to can not use '$name', which comes from that tree"))
                }
                for (i in 0 until t.childCount) visit(t.getChild(i))
            }
            visit(forwarding.forward)
        }
    }

    /**
     * Reports attributes and constants that depend on themselves, also through functions. Cycles through a circular
     * attribute are allowed (they are what circular attributes are for), as are recursive functions.
     */
    private fun checkCyclicDependencies(root: ForgeParser.RootContext) {
        val references = mutableMapOf<Symbol, MutableSet<Symbol>>()

        fun add(sym: Symbol, tree: ParseTree, sameNode: Boolean = false) {
            references.getOrPut(sym) { mutableSetOf() } += collectReferences(tree, sameNode)
        }

        // the equations of attributes depend on the attributes of their own node, those read on `this`; reading one
        // on another node, `this.next.len` in `syn L.len`, recurses through the tree and is no cycle
        for (synImpl in root.synDef()) {
            if (synImpl.syn == null) continue
            add(synImpl.symbol ?: continue, synImpl, sameNode = true)
        }
        for (circular in root.circularDef()) {
            add(circular.symbol ?: continue, circular, sameNode = true)
        }
        for (forwarding in root.nodeDef().mapNotNull { it.forwarding() } + root.nodeInterfaceImpl().mapNotNull { it.forwarding() }) {
            add(forwarding.symbol ?: continue, forwarding.forward, sameNode = true)
        }
        for (func in root.function()) {
            add(func.symbol ?: continue, func)
        }
        for (coll in root.coll()) {
            add(coll.symbol ?: continue, coll)
        }
        for (contrib in root.contrib()) {
            add(contrib.symbol ?: continue, contrib)
        }
        // constants are inlined: a function that uses a constant whose value calls it calls itself
        for (const in root.constDef()) {
            add(const.symbol ?: continue, const.value)
        }

        val visited = mutableSetOf<Symbol>()
        val stack = mutableListOf<Symbol>()
        val reported = mutableSetOf<Symbol>()

        fun visit(sym: Symbol) {
            val index = stack.indexOf(sym)
            if (index >= 0) {
                val cycle = stack.subList(index, stack.size)
                // cycles of constants alone were reported when they were attributed; functions may be recursive (their
                // values are not cached), but a cycle through an attribute or a constant never ends
                if (cycle.none { it is CircularSymbol } && !cycle.all { it is ConstSymbol } && !cycle.all { it is FunctionSymbol } && reported.add(sym)) {
                    log.diag(cyclicDependencyDetected(sym.span, cycle.joinToString(" -> ") { it.name } + " -> " + sym.name))
                }
                return
            }
            if (sym in visited) return
            visited.add(sym)
            stack.add(sym)
            for (ref in references[sym] ?: emptySet()) {
                visit(ref)
            }
            stack.removeAt(stack.size - 1)
        }

        for (sym in references.keys.toList()) {
            visit(sym)
        }
    }


    /**
     * The functions, constants and attributes [tree] uses. With [sameNode], only the attributes it reads on `this`
     * (or without a receiver); functions use the attributes of their arguments, which may be `this`, so all count.
     */
    private fun collectReferences(tree: ParseTree, sameNode: Boolean = false): Set<Symbol> {
        val found = mutableSetOf<Symbol>()
        fun onThis(receiver: ForgeParser.ExpressionContext): Boolean =
            receiver is ForgeParser.ThisExprContext || receiver is ForgeParser.EnclosedContext && onThis(receiver.expression())
        fun member(symbol: Symbol?, receiver: ForgeParser.ExpressionContext) {
            if (symbol == null) return
            if (sameNode && symbol is NodeBoundAttributeSymbol && !onThis(receiver)) return
            found.add(symbol)
        }
        fun visit(t: ParseTree) {
            when (t) {
                is ForgeParser.FunctionCallContext ->  if (t.symbol != null) found.add(t.symbol!!)
                is ForgeParser.MethodCallContext -> member(t.symbol, t.receiver)
                is ForgeParser.IdentifierContext -> if (t.symbol != null) found.add(t.symbol!!)
                is ForgeParser.FieldAccessContext -> member(t.symbol, t.receiver)
            }
            for (i in 0 until t.childCount) visit(t.getChild(i))
        }
        visit(tree)
        return found
    }

}
