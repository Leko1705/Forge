[Forge documentation](../README.md) › [Language reference](README.md) › Attributes

# Attributes

Attributes are the facts a program computes about the nodes of its tree. Each attribute is declared once with its
type and has equations that say how it is computed for the different kinds of nodes. Forge evaluates an attribute the
first time it is read, caches the value for that node, and finds the order of evaluation by itself. An attribute that
depends on itself, through any number of other attributes and functions, is an error, unless the cycle goes through a
circular attribute. [How Forge thinks](../guide/concepts.md) explains the idea, and the
[user guide](../guide/README.md) introduces the main kinds of attributes one at a time.

| Kind                | Declaration                                                     | Meaning                                                       |
|---------------------|-----------------------------------------------------------------|---------------------------------------------------------------|
| Synthesized         | `syn Expr.type: Type` and `syn Plus.type: Type = ...`           | computed from the node, by an equation for its kind of node   |
| Synthesized default | `syn Expr.size: int = 1` (on an interface)                      | the equation for all nodes below it that have none of their own |
| Inherited           | `inh env: Env = init` and `inh Block.env { stmts[i] <- ... }`   | given to a node by its parent                                 |
| Collection          | `coll Program.diags: List<D> = []` and `contrib Expr -> target.diags = ...` | combined from contributions of the whole tree |
| Circular            | `circular([]) Vertex.liveIn: List<str> = ...`                   | may depend on itself; computed as a fixpoint                  |
| Child               | `child syn Program.builtins: List<Decl> = [...]`                | a tree that becomes a child of the node                       |

Attributes are read like fields, `this.type` or `e.type`, except for inherited attributes, which can only be read on
`this`.

## Synthesized attributes

`syn Expr.type: Type` declares an attribute `type` for every `Expr`. Without a value it is abstract, and every
concrete node that implements `Expr` needs an equation for it, such as `syn Plus.type: Type = ...`. Forge reports a
node without one. In an equation, `this` is the node, so `this.left.type` reads the attribute of a child.

A declaration on an interface node can have a value, `syn Expr.size: int = 1`. It is then the default: the equation
for every node below the interface that has none of its own. When several equations could apply to a node, through
interfaces that implement each other, the most specific one is used.

An attribute can also be declared directly on a concrete node, `syn Program.output: List<str> = ...`, without an
interface declaration.

## Inherited attributes

An inherited attribute is declared once for all nodes, with a default value:

```
inh env: List<Decl> = []
```

Its equations are written at the parent and give the value for the parent's children:

```
inh Block.env {
    stmts[i] <- if i == 0 then this.env else this.stmts[i - 1].after
}
inh Function.env { body <- this.env ++ this.params }
```

Inside the braces, `this` is the parent. A child that is a single node is named by its field, `body <- ...`. For a
list of children, `stmts[i] <- ...` gives the value for each element, and `i` is its index. For a map of children (see
child attributes below), `byName[k] <- ...` gives the value by the key `k`. One `inh` block can have equations for
several children. A `where` after the braces names values for all its equations:

```
inh Block.env {
    stmts[i] <- outer ++ this.stmts[0:i].map { it.declared }
    result <- outer
} where outer = this.env ++ this.locals
```

A child that its parent has no equation for gets the parent's own value. So an attribute passes down through any
number of nodes that don't mention it, and an equation only needs to be written where the value changes. A node with
no parent at all, the root of a tree, gets the default from the declaration.

## Collection attributes

A collection attribute is combined from *contributions*, which nodes anywhere in the tree make:

```
coll Program.diagnostics: List<Diagnostic> = []
contrib Var -> this.program!!.diagnostics = diagnostics ++ [Diagnostic("unknown name", spanOf(this))]
contrib Call -> this.program!!.diagnostics as found = if this.ok then found else found ++ [...]
```

The `coll` declaration gives the node that owns the attribute, its type and its initial value. A `contrib` gives the
kind of node that contributes, the node it contributes to (an expression, usually an inherited attribute that leads
to the owner, or `this` for a node that contributes to itself), and the new value. In the new value, the name of the
attribute, or the name after `as`, is the value so far.

To compute the attribute, Forge goes through the whole tree that the owner is part of in preorder, the parent before
its children and the children in order, starting with the initial value. Each node of a contributing kind whose
target is the owner applies its contribution. A node with several contributions to the same attribute applies them
in the order of their declarations.

The tree a collection goes through is the one that was parsed or built. The trees that child attributes compute are
not part of it, and neither are the trees that nodes [forward](#forwarding) to: the contributions of their nodes are
not collected, and a collection that numbers nodes, such as a list of all functions, does not contain them.

## Circular attributes

`circular(init) Node.attr: T = equation` declares an attribute whose equation may depend on itself, also through other
nodes and other circular attributes. That is what data flow analyses on graphs with loops need:

```
circular([]) Vertex.liveOut: List<str> = cfg.succ(this).fold(none) { acc, s -> acc.union(s.liveIn) } where none: List<str> = []
circular([]) Vertex.liveIn: List<str> = this.uses.union(this.liveOut - this.defs)
```

Evaluation starts with `init` for every node involved, and evaluates all their equations again until no value
changes, comparing with `==`. The equations must be monotone, as in every data flow analysis: for example, sets that
start empty and only grow. While a fixpoint is being computed, no other attribute caches its value, because it may
depend on approximations. A circular attribute can be declared on several kinds of nodes, and the most specific
declaration applies.

## Child attributes

`child syn` declares a synthesized attribute whose value is a tree that is not in the source but becomes a child of
the node, also known as a nonterminal or higher-order attribute. Its parent is the node, so inherited attributes
reach it, and its nodes have attributes like any others. Typical uses are built-in declarations, desugared code, and
types represented as trees.

```
child syn Program.builtins: List<Decl> = [TypeDecl("int"), TypeDecl("str")]
child syn Program.byName: Map<str, Decl> = {"int": TypeDecl("int")}

inh env: List<Decl> = []
inh Program.env {
    decls[i]    <- this.builtins ++ this.decls      // the program sees the builtins
    builtins[i] <- []                                // equations for the new children, as for fields
    byName[k]   <- []                                // a map: by the key
}
```

The value of a child attribute is a node, an optional node, a list of nodes, or a map whose values are nodes (the
keys are not children). It is computed once and cached like any attribute. `child` is written where the attribute
is declared, and its equations, `syn Assign.lowered: Stmt = ...` for `child syn Stmt.lowered: Stmt`, are child
attributes too. `child` is a keyword only before `syn`.

A node has one parent. A node that already has a parent and becomes a child again, as a field of a new node or in the
value of a child attribute, is copied: the copy, with the whole tree below it and its position from `spanOf`, becomes
the child, and the original stays where it is. So `child syn Assign.lowered: Stmt = Assign(this.name, this.value)`
does not take `value` away from the original `Assign`, and the copy gets the inherited attributes of its new place.

## Forwarding

`node N(...): I by tree`, or `for N impl I by tree`, makes a node mean another tree. Every attribute of `I`, and of
the interfaces of `I`, that `N` has no equation for is taken from the tree. The tree is a child attribute of `N`
named `forward`, so it gets the inherited attributes of `N`. `N` itself stays in the tree as it was written, so its
own equations can report errors in its own terms:

```
node CompoundAssign(name: str, op: str, value: Expr): Stmt by Assign(this.name, Bin(this.op, Var(this.name), this.value))

// x += e: checked as written, everything else (type, code, flows, ...) comes from the Assign
syn CompoundAssign.errors: List<Diag> = if this.value.type == Type.INT then [] else [Diag("'+=' needs a number", spanOf(this))]

inh CompoundAssign.env { forward <- this.env }     // the tree's inherited attributes can be given, as for any child
```

An attribute of a forwarding node comes from its own equation if there is one, else from the tree, else from a
default of an interface, so the tree comes before defaults. A node that forwards therefore needs no equations for the
abstract attributes of `I`. For each [graph](graphs.md), a node that forwards and has no `flow` of its own has the
flow of the tree: control enters the tree, and its `next` and other ports lead where those of the node do. The nodes
of the tree that have no position of their own get that of `N`, so that errors found in the tree point at what was
written.

A node forwards to one tree. The tree cannot use the attributes it provides itself, as in `by f(this.code)` with
`code` coming from the tree, nor `forward`. `by` is a keyword only in this position.

---

← [Files and modules](modules.md) · [Language reference](README.md) · Next: [Graphs and flows](graphs.md) →
