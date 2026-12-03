[Forge documentation](../README.md) › [User guide](README.md) › How Forge thinks

# How Forge thinks

This page explains the model behind Forge without going into syntax. It is useful to read once, before or after the
tutorial, because it explains why Forge programs look the way they do.

## A compiler is a tree and facts about it

Most of what a compiler does after parsing can be described as facts about the nodes of a syntax tree. An
expression has a type. A name refers to a declaration. A statement is reachable or it isn't. A function has some
number of local variables, and a loop has a label for its end. The generated code for a node is a fact about it too.
Writing a compiler is mostly deciding what these facts are and how each one follows from the others.

In a conventional compiler the facts are computed by passes, code that walks the tree in a particular order and
stores results in fields or side tables. The order is the hard part. The type checker must run after name resolution,
the code generator after both. When one analysis needs a fact that is only computed in a later pass, you restructure
the passes.

Forge drops the passes. You declare the facts, which Forge calls *attributes*, and for each kind of node you write an
*equation* saying how the fact is computed. Forge reads all the equations, works out which facts each one depends
on, and generates code that computes a fact the first time someone asks for it and caches it from then on. This is
an *attribute grammar*, a technique that has been around since the 1960s. Forge combines it with a modern
expression language, a parser and code generation for several languages.

## Three directions

Every attribute belongs to one of a few kinds, which differ in where the information comes from.

A *synthesized* attribute (`syn`) is computed from the node itself and its children. Values, types and generated
code are typically synthesized, because the type of `a + b` follows from the types of `a` and `b`. Information flows
from the leaves towards the root.

An *inherited* attribute (`inh`) is given to a node by its parent. Scopes, expected types and the enclosing function
are inherited: a variable cannot know what is in scope by looking at its children, but its parent statement knows,
and its parent block before that. Information flows from the root towards the leaves, and a node that says nothing
passes its own value on to its children.

A *collection* attribute (`coll`) is assembled from contributions anywhere in the tree. A list of error messages is
the classic case. So is the constant pool of a class file, to which every instruction adds the constants it uses.
Information flows from everywhere to one node.

Two further kinds handle special cases. A *circular* attribute may depend on itself and is computed as a fixpoint,
which is what data flow analyses on graphs with loops need. A *child* attribute computes a whole new tree that
becomes a child of the node, so that the new tree gets attributes of its own. Lowering a `for` loop to a `while` loop
is a child attribute, for example.

## Checked before it runs

Because the equations say exactly what depends on what, Forge can check a lot before any code is generated. It
reports an attribute that some kind of node has no equation for, an equation of the wrong type, a name that resolves
to nothing, and a cycle among attributes that are not declared circular. It also checks that the cases of a `match`
cover every value and that each case can be reached, and it warns about null checks that can never fail. The
expression language has no mutable variables and no loops. Everything is a value, which is what makes this kind of
checking and the caching of attributes safe.

## The other parts

Two more parts of Forge sit next to the attributes. *Parsers* are declared with rules in the same file. They are
packrat parsers with operator precedence built in, and they produce the nodes of the tree directly. *Graphs* are
built from the tree by *flows*, one for each kind of node, that say where control enters a construct and where it
goes next. The result is a control flow graph that attributes can be computed on like the tree.

## What comes out

The output of Forge is a library, not a program. It contains a class (or the equivalent) for each node, a property or
function for each attribute, a parser object, and a small runtime. Your own code, the driver, calls the parser, reads
attributes from the result and decides what to do with them. The driver is usually a few lines: read a file, call
the parser, print the errors or write the output. Because the library is plain code in the language of your choice,
you can also embed it in a larger application, such as an editor, a web page or a build tool.

---

← [Where to go from here](06-next-steps.md) · [User guide](README.md) · Next: [Language reference](../reference/README.md) →
