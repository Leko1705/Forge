[Forge documentation](../README.md) › [Language reference](README.md) › Parsers

# Parsers

A Forge program can declare parsers that read source text, or bytes, directly into its nodes. They are *packrat*
parsers: the result of each rule at each position is remembered, so backtracking is cheap, and rules may be left
recursive, as in `rule P.path: str -> l: path '\.' r: ident { l + "." + r } | ident`. Chapter 3 of the user guide,
[Reading source text](../guide/03-parser.md), introduces them with an example.

```
parser Calc skip '(\s|//[^\n]*)+' keywords 'let' 'while'   // skipped before terminals (default '\s+')

rule Calc.program: Program -> stmts: stmt* { Program(stmts) }
rule Calc.ident: str -> '[A-Za-z_]\w*'                     // never matches a keyword
rule Calc.args: List<Expr> -> first: expr rest: (',' expr)* { [first] ++ rest }

rule Calc.expr: Expr                                         // abstract rule: alternatives and operators
rule Calc.expr: Num -> n: '\d+' { Num(n.toInt()) }
rule Calc.expr: Expr -> '\(' e: expr '\)' { e }
rule Calc.expr: Expr @prefix(30) -> '-' e: expr { Neg(e) }
rule Calc.expr: Expr @infixLeft(10) -> l: expr op: ('\+' | '-') r: expr { Bin(op, l, r) }
rule Calc.expr: Expr @infixRight(40) -> l: expr '\^' r: expr { Pow(l, r) }
rule Calc.expr: Expr @postfix(50) -> e: expr '!' { Fact(e) }
rule Calc.expr: Expr @infixRight(2) -> c: expr '\?' a: expr ':' b: expr { Cond(c, a, b) }
```

## The parser declaration

`parser Calc` declares a parser. `skip` gives a regular expression that is skipped before each terminal, by default
`'\s+'`, so comments are usually part of it. `keywords` lists the reserved words of the language.

## Rules

`rule Calc.name: Type -> ...` declares a rule of the parser, with the type of what it produces. The part after the
arrow is what it matches, and an optional *producer* in braces at the end builds the result.

| Syntax                     | Meaning                                                                         |
|----------------------------|---------------------------------------------------------------------------------|
| `'regex'`                  | a terminal, a Java regular expression; its value is the matched text            |
| `name`, `label: x`         | another rule; a label names a value for the producer `{ ... }`                  |
| `x?` `x*` `x+` `x[n]`      | optional, any number, at least one, exactly `n` (an expression, which may use earlier labels) |
| `(a b \| c)`               | grouping and ordered choice: the first alternative that matches                 |
| `&x` `!x`                  | lookahead: `x` must (or must not) match here; consumes nothing                  |
| `a ^ b`                    | a pin: after `a`, the sequence is committed; see [Error recovery](#error-recovery) |

Without a producer, a sequence returns its only unlabeled element that has a value, as in `'(' expr ')'`, or the text
of a single terminal, or the texts of a sequence of terminals.

A terminal that is a plain literal, such as `'fun'` or `'\+'`, does not match the start of a longer word: `'fun'`
does not match in `funny`. Other terminals never match a keyword of their parser, which is why the `ident` rule above
cannot match `let`. A terminal that is not a valid regular expression is matched literally, with a warning.

## Abstract rules and operators

A rule without an arrow, `rule Calc.expr: Expr`, is *abstract*. Each later rule of the same name is one of its
alternatives, and they are tried in order. The type of an alternative can be more specific than that of the abstract
rule, as `Num` is above.

Alternatives can be operators, with a precedence (higher binds more strongly) and an associativity: `@prefix(p)`,
`@infixLeft(p)`, `@infixRight(p)` and `@postfix(p)`. The rule itself at the start of the sequence is the left
operand, at the end the right operand (parsed with the right binding strength), and in the middle, as in the
conditional operator above, a whole expression. Parsing works by precedence climbing, so no separate rule per level of
precedence is needed: `1 + 2 * 3 ^ 4 ^ 5` is `1 + (2 * (3 ^ (4 ^ 5)))`.

## Binary input

`parser P binary` parses bytes instead of text: a `List<int>`, or a `ByteArray` from Kotlin. It reads big-endian, at
any bit position. Bit patterns are written `0xCAFE` and `0b0101`, and the primitives are `@u1`, `@u2`, `@u4`, `@bit`,
`@uint(n)`, `@sint(n)` (two's complement) and `@bytes(n)`. Text terminals work at byte boundaries, one character per
byte. Nothing is skipped by default.

```
parser ClassFile binary
rule ClassFile.version: int -> 0xCAFEBABE minor: @u2 major: @u2 { major }
```

## Calling a parser

`Calc.program(source)` parses the whole input with the rule `program` and returns its result. From Kotlin there is a
second parameter, the name of the input, which appears in error messages.

A failed parse throws a `ParseException` for the furthest position the parser reached, with `line`, `column`,
`offset` and `expected`, and a message such as
`main.calc:2:11: expected number or ident or '(', found end of input`, or for binary input
`byte 0: expected 0xCAFE, found 0xCA`. Tokens, which are rules that consist of a single regular expression, are named
by their rule in these messages. What was found is the word at that position, or the character if no word starts
there.

`Calc.programWithErrors(source)` parses the same input, but recovers from errors where the grammar says how and
returns them with the tree; see [Error recovery](#error-recovery).

## Error recovery

By default a parser stops at the first syntax error. An editor, or a compiler that reports all errors of a file at
once, needs a tree for the rest of the input too. Two additions to a grammar say how to get it: *pins* say where a
rule is committed, and `recover` says what a rule becomes when it fails after its pin.

```
node BadStmt(message: str, name: str?): Stmt
node BadExpr(message: str): Expr

rule Mini.stmt: Stmt
    recover while !(';' | 'end' | 'let' | 'print') then ';'? { BadStmt(error.message, null) }
rule Mini.stmt: Let -> 'let' ^ name: ident '=' value: expr ';' { Let(name, value) }
    recover while !(';' | 'end' | 'let' | 'print') then ';'? { BadStmt(error.message, name) }
rule Mini.stmt: Print -> 'print' ^ value: expr ';' { Print(value) }

rule Mini.expr: Call -> name: ident '\(' ^ args: arguments? '\)' { Call(name, args ?: []) }
    recover while !('\)' | ';') then '\)'? { BadExpr(error.message) }
```

**Pins.** `^` in a sequence commits it: once the items before the pin have matched, a mismatch of a later item is an
error, not a reason to try the next alternative. Above, input that starts with `let` is a `let` statement, whatever
follows. Only the first `^` of a sequence counts.

**`recover`.** After a rule, `recover while cond then x { producer }` handles the errors of that rule:

1. The parser records the error.
2. It skips input while `cond` holds. `!(...)` skips up to one of the tokens in parentheses: they are where the next
   statement, or the end of this one, starts. It skips a word or another character at a time (a byte of binary input).
3. It parses `then`, if given: here an optional `;`, so that the next statement does not start with it.
4. It returns the producer's value, the *error node*. The producer sees `error`, a `ParseError`, and the labels of
   the rule, as optional values, since they may not have been parsed: `name` is a `str?` above.

`recover` on an abstract rule, such as `Mini.stmt` above, handles the errors of all its alternatives. On an
alternative, it handles those of the alternative and overrides that of the abstract rule; there it can use the
alternative's labels, if the alternative has one option (no `|` at its top). On a rule with several options, the
producer sees no labels. The innermost `recover` around an error handles it: above, a broken argument list becomes a
`BadExpr`, and the `print` statement around it goes on.

Recovery only applies to errors after a pin. A rule that fails without one fails as before, and the parser backtracks:
`stmt*` ends where no statement starts, as it should. A recovery whose `then` does not match does not apply, and the
error goes on to the enclosing `recover`. Inside a lookahead (`&x`, `!x`) nothing is recovered.

**Parsing with recovery.** `Calc.programWithErrors(source)` parses with recovery and returns a
`ParseResult<Program>`: `value`, the tree with its error nodes, and `errors`, the `ParseError`s in the order of the
input. `value` is `null` if the input could not be recovered, when an error had no `recover` around it.
Input left after the rule is an error too, and `value` is the tree of what was read. `Calc.program(source)` does not
recover: it throws a `ParseException` at the first error, after a pin where the error is.

A `ParseError` has a `message` (`expected ';', found 'print'`, without the position), a `span` (where the parser
found what it did not expect; the `length` and `text` are those of the word or character found) and `expected`, the
list of what would have matched there.

```
val result = Mini.programWithErrors(source, "demo.mini")
for (e in result.errors) println(e)          // demo.mini:3:10: expected ';', found 'print'
```

The error nodes are ordinary nodes, so the attributes decide what they mean. Usually they mean as little as possible,
so that an error is reported once:

```
syn BadStmt.declares: List<str> = if this.name == null then [] else [this.name]   // a broken let still declares x
```

## Positions

`spanOf(node)` returns the `Span` a node was parsed from, or `null` for a node that was built rather than parsed. A
`Span` has the fields `source`, `line`, `column`, `offset`, `length` and `text`.

A node gets the span of the innermost rule that returned it. That includes the nodes a producer builds inside a
list, a tuple or a map, as in `{ names.map { Let(it, Num(n)) } }`, and the children of those nodes that have no
position yet: they all get the span of the rule.

---

← [Graphs and flows](graphs.md) · [Language reference](README.md) · Next: [The standard library](standard-library.md) →
