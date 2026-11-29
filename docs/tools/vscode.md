[Forge documentation](../README.md) › VS Code and the language server

# VS Code and the language server

Editors other than IntelliJ get Forge support through a language server, [forge-lsp](../../forge-lsp). It speaks the
Language Server Protocol over standard input and output, so it works with VS Code, Neovim, Helix, Zed, Emacs and any
other editor with an LSP client. For VS Code there is an extension, [forge-vscode](../../forge-vscode), that starts the
server for you. Like the IntelliJ plugin, the server uses the Forge compiler itself.

## What the server does

The server reports *diagnostics*: the syntax errors of the compiler's parser and the errors and warnings of its
analysis, with their codes such as `E009`. A change to an open file rechecks the other open files that import it,
even before it is saved.

*Completion* offers members after `.`, names in scope and keywords, as in IntelliJ, and it is triggered by `.` and
`@`. *Go to definition* works for names, also into imported files and the standard library, and from an `import` to
its file. *Find references* searches the open files. *Hover* shows the signature, the documentation comment, the
kind of declaration, the type, and what a declaration implements or overrides.

The server also provides the *document symbols* for the outline and breadcrumbs, with fields, children, enum
constants, modules with their declarations and traits with their members. *Semantic tokens* color names by what the
compiler resolves them to: `attribute`, `port`, `graph`, `parser` and `rule` are token types of their own, modules
are `namespace`s and traits `interface`s. Declarations and block comments can be *folded*.

## Using the server in any editor

The server needs Java 21 or newer. Build it in the Forge repository and start it with `java -jar`:

```
./gradlew :forge-lsp:serverJar   # forge-lsp/build/libs/forge-lsp-<version>-all.jar
java -jar forge-lsp/build/libs/forge-lsp-1.0-SNAPSHOT-all.jar
```

Configure your editor's LSP client to run that command for `.forge` files.

## The VS Code extension

The extension starts the server with a Java installation it finds in the setting `forge.java.home`, in `JAVA_HOME`,
or on the `PATH`. Until the server's semantic tokens arrive, it highlights with a TextMate grammar of its own. The
command **Forge: Compile**, in the editor's run menu, the context menus and the command palette, runs the compiler
on the current file with the options from the settings.

| Setting | Meaning |
|---|---|
| `forge.java.home` | The Java installation that runs the server and the compiler. |
| `forge.server.path` | Another jar of the language server, for example one built from the repository. |
| `forge.server.vmArguments` | Arguments for the Java VM of the server, such as `-Xmx1g`. |
| `forge.compile.outputDirectory`, `.package`, `.target`, `.optimize`, `.keep` | The options of the compiler (`-d`, `-p`, `-t`, `-opt`, `-keep`). The output directory is `build/generated/forge` by default, relative to the workspace folder. |
| `forge.trace.server` | Traces the messages between VS Code and the server, in the output channel "Forge". |

To build and install the extension:

```
cd forge-vscode
npm install
npm run server && npm run build   # the server jar (built with Gradle) and the bundled extension
npm run package                   # forge-vscode-1.0.0.vsix
code --install-extension forge-vscode-1.0.0.vsix
```

To try changes to the extension, open the `forge-vscode` folder in VS Code and run **Run the Forge extension** (F5).
It opens the examples of the repository in a window with the extension loaded. The tests are described in
[Working on Forge](../development.md).

---

← [The IntelliJ plugin](intellij.md) · [Forge documentation](../README.md) · Next: [Kiln](../examples/kiln.md) →
