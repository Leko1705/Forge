# Forge

Forge is a language for writing compilers. You describe the syntax tree of your language, the facts you want to know
about it as attributes (types, scopes, errors, generated code), and a parser, all in one `.forge` file. Forge checks
the description and generates a complete, dependency-free compiler in Kotlin, Java, Python, C++, Rust, OCaml or
JavaScript.

```
node Expr
node Num(digits: str): Expr
node Binary(op: str, left: Expr, right: Expr): Expr

syn Expr.value: int
syn Num.value: int = this.digits.toInt()
syn Binary.value: int = if this.op == "+" then this.left.value + this.right.value else this.left.value * this.right.value

parser Calc skip '\s+'
rule Calc.expr: Expr
rule Calc.expr: Num -> digits: '\d+' { Num(digits) }
rule Calc.expr: Expr @infixLeft(10) -> l: expr op: '\+' r: expr { Binary(op, l, r) }
rule Calc.expr: Expr @infixLeft(20) -> l: expr op: '\*' r: expr { Binary(op, l, r) }
```

`Calc.expr("1 + 2 * 3").value` is 7. You don't write tree walks, visitors or passes: each equation says what one
value is, and Forge works out the order of evaluation and caches every result.

```
./gradlew installDist
build/install/forge/bin/forge -f calc.forge -d out -p calc     # writes out/calc.kt in package calc
```

## Documentation

The documentation is in [docs](docs/README.md). [Getting started](docs/getting-started.md) shows how to build and run
the compiler, and the [user guide](docs/guide/README.md) is a tutorial that builds a small language step by step.
The [language reference](docs/reference/README.md) describes every part of Forge, and there are pages on the
[targets](docs/tools/targets.md), the [IntelliJ plugin](docs/tools/intellij.md) and
[VS Code](docs/tools/vscode.md).

For a larger example, [Kiln](docs/examples/kiln.md) is an imperative language whose compiler, written in Forge,
produces JVM class files.
