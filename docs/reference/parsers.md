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
by their rule in these messages.

## Positions

`spanOf(node)` returns the `Span` a node was parsed from, or `null` for a node that was built rather than parsed. A
`Span` has the fields `source`, `line`, `column`, `offset`, `length` and `text`.

A node gets the span of the innermost rule that returned it. That includes the nodes a producer builds inside a
list, a tuple or a map, as in `{ names.map { Let(it, Num(n)) } }`, and the children of those nodes that have no
position yet: they all get the span of the rule.

---

← [Graphs and flows](graphs.md) · [Language reference](README.md) · Next: [The standard library](standard-library.md) →
