[Forge documentation](../README.md) › [Language reference](README.md) › Graphs and flows

# Graphs and flows

Many analyses in a compiler work on a graph rather than on the tree: liveness and reaching definitions on the control
flow graph, recursion on the call graph. Forge has graphs as builtin types, and it can build control flow graphs from
the tree declaratively, one `flow` per kind of node.

## The graph types

`Vertex` is an interface node that every node implements, and so do the synthetic vertices and exit vertices of
flows. Attributes can be declared on it, `syn Vertex.uses: List<str> = []`, and then every node and every vertex has
them. Vertices are compared by identity.

`Edge(from, to, label)` is a record with a `label` of type `str?`.

`Graph` is a graph with an entry vertex. It has the fields `entry`, `vertices`, `edges` and `root` (`null` for a graph
made with `graphOf`), and the methods `succ(v)` and `pred(v)` (the successors and predecessors of a vertex), `outEdges(v)`, `inEdges(v)`,
`contains(v)`, `indexOf(v)`, `exit(port)`, `reachable()`, `postorder()`, `reversePostorder()`, and `toDot()`, which
returns the graph in Graphviz' dot format.

`graphOf(entry, edges)` builds a graph from a list of edges. That is how a program builds graphs that do not follow
the tree, such as a call graph or the control flow between the instructions of a method.

## Flows: graphs from trees

A graph definition, `graph cfg: Function`, builds one graph for each node of the given kind, here one control flow
graph per function. The graph is assembled from the *flows* of the nodes below that root. A flow says where control
enters a construct and where it goes from each of its parts:

```
port onTrue, onFalse                  // named exits of flows; `next` is built in
inh port break, return                // inherited: looked up through the enclosing flows

graph cfg: Function

flow cfg: Function(_, body) { entry(body); body -> next }
flow cfg: Block(stmts) { sequence(stmts) }
flow cfg: Assign { entry(this); this -> next }
flow cfg: While(cond, body) {
    entry(cond)
    onTrue(cond) -> body
    onFalse(cond) -> next
    body -> cond
    break(body) -> next
}
flow cfg: Break { entry(this); this -> break }
flow cfg: Expr {
    entry(this)
    if bound(onTrue) { this -> onTrue with "true"; this -> onFalse with "false" } else { this -> next }
}
```

Inside a flow, `this` (the node) and the vertices declared with `vertex name` or `vertex name = "label"` are vertices
of the graph. Every other node that appears is a child and stands for the child's own flow. The fields of the node can
be bound by position after its name, as in `While(cond, body)`, where `_` skips a field.

| Statement                  | Meaning                                                                         |
|----------------------------|---------------------------------------------------------------------------------|
| `entry(x)`                 | control enters this flow at `x`: a vertex, a child, or a port such as `next`    |
| `a -> b`, `a -> b with "l"`| if `a` is a vertex, an edge to `b` (with a label); if `a` is a child, its `next` leads to `b` |
| `port(child) -> b`         | that port of the child leads to `b`, for example `onTrue(cond) -> body`         |
| `sequence(xs)`             | the children `xs` one after another, then `next`                                |
| `if c { .. } else { .. }`, `for x in xs { .. }` | statements that apply under a condition, or for each element    |
| `bound(port)`              | whether the parent connected this port of the node (for inherited ports, or an ancestor) |

*Ports* are the named exits of a flow. `next` is built in and means "what comes after this construct". Others are
declared with `port`, like `onTrue` and `onFalse` for conditions, and connected by the parent's flow. An *inherited*
port, declared with `inh port`, is looked up through the enclosing flows, which is how `break` in the example finds
the end of the nearest loop without every statement in between passing it on. `bound` lets a flow behave differently
depending on its context: the `Expr` flow above branches when its parent uses it as a condition, and continues
straight on otherwise.

The most specific flow applies to a node. Ports that are not connected at the root lead to exit vertices, which
`g.exit("return")` returns.

Graphs are reached through the graph definition. `cfg.get(f)` is the graph of the root `f`, `cfg.of(v)` the graph a
vertex belongs to, and `cfg.succ(v)` and `cfg.pred(v)` are the neighbours of a vertex in its graph.

The [Kiln](../examples/kiln.md) compiler uses a flow graph to find missing `return` statements and unreachable code,
and computes the liveness of local variables on it with circular attributes.

---

← [Attributes](attributes.md) · [Language reference](README.md) · Next: [Parsers](parsers.md) →
