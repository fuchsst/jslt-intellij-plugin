package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.childrenOfType
import com.intellij.psi.util.elementType
import com.intellij.util.ProcessingContext
import com.schibsted.spt.data.jslt.impl.BuiltinFunctions
import net.stefanfuchs.jslt.intellij.language.execution.JsltExecutionSettings
import net.stefanfuchs.jslt.intellij.language.execution.JsltRunner
import net.stefanfuchs.jslt.intellij.language.psi.*

class JsltCompletionContributor : CompletionContributor() {

    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withLanguage(JsltLanguage),
            object : CompletionProvider<CompletionParameters>() {
                override fun addCompletions(
                    parameters: CompletionParameters,
                    context: ProcessingContext,
                    resultSet: CompletionResultSet
                ) {
                    val position = parameters.position
                    val parent = position.parent

                    // Do not complete inside strings, comments, or declaration names
                    if (position.elementType == JsltTypes.STRING ||
                        position.elementType == JsltTypes.COMMENT ||
                        parent is JsltLetVariableDecl ||
                        parent is JsltFunctionDeclNameDecl ||
                        parent is JsltFunctionDeclParamDecl
                    ) {
                        return
                    }

                    // 1. JSON path completion after '.' (e.g. .user.name)
                    if (isDotContext(position)) {
                        addJsonPathCompletions(parameters, position, resultSet)
                        return
                    }

                    // 2. Imported function completion (e.g. alias:func)
                    addImportedFunctionCompletions(parameters, resultSet)

                    if (position.elementType == JsltTypes.IDENT) {
                        // 3. Language keywords
                        val keywords = listOf("false", "true", "null", "let", "if", "else", "for", "import", "def")
                        keywords.forEach { kw ->
                            resultSet.addElement(LookupElementBuilder.create(kw).bold())
                        }

                        // 4. Built-in functions with parentheses insert handler
                        val allBuiltinNames = (BuiltinFunctions.functions.keys +
                            JsltBuiltinFunctions.getAllFunctionNames()).toSet().sorted()

                        allBuiltinNames.forEach { funcName ->
                            val spec = JsltBuiltinFunctions.getSpec(funcName)
                            val desc = spec?.description ?: ""
                            val zeroArgs = spec?.hasZeroArgsOnly == true
                            resultSet.addElement(
                                LookupElementBuilder
                                    .create(funcName)
                                    .withIcon(AllIcons.Nodes.Function)
                                    .withTypeText("built-in", true)
                                    .appendTailText("()", true)
                                    .withTailText(if (desc.isNotEmpty()) " - $desc" else "", true)
                                    .withInsertHandler(functionInsertHandler(zeroArgs))
                            )
                        }

                        // 5. User-defined functions in current file
                        parameters.originalFile
                            .childrenOfType<JsltFunctionDecl>()
                            .forEach { funcDecl ->
                                val name = funcDecl.name ?: return@forEach
                                val paramCount = funcDecl.functionDeclParamList?.functionDeclParamDeclList?.size ?: 0
                                val paramText = if (paramCount == 0) "()" else "($paramCount param${if (paramCount > 1) "s" else ""})"
                                resultSet.addElement(
                                    LookupElementBuilder
                                        .create(name)
                                        .withIcon(AllIcons.Nodes.Method)
                                        .withTypeText(funcDecl.containingFile.name)
                                        .appendTailText(paramText, true)
                                        .withInsertHandler(functionInsertHandler(paramCount == 0))
                                )
                            }
                    }
                }
            }
        )
    }

    private fun isDotContext(position: PsiElement): Boolean {
        val prev = PsiTreeUtil.prevVisibleLeaf(position)
        if (position.elementType == JsltTypes.DOT) return true
        if (prev?.elementType == JsltTypes.DOT) return true
        if (position.parent is JsltDotKey) return true
        return false
    }

    private fun addJsonPathCompletions(
        parameters: CompletionParameters,
        position: PsiElement,
        resultSet: CompletionResultSet
    ) {
        val originalFile = parameters.originalFile.virtualFile ?: return
        val pairedJsonPath = JsltExecutionSettings.getInstance(originalFile.let { parameters.originalFile.project })
            .getPairedJsonPath(originalFile.path) ?: return

        val pathSegments = extractDotPathBefore(position)
        val keys = JsltRunner.getJsonKeysAtPath(pairedJsonPath, pathSegments)
        keys.forEach { key ->
            resultSet.addElement(
                LookupElementBuilder
                    .create(key)
                    .withIcon(AllIcons.Nodes.Property)
                    .withTypeText("json field", true)
            )
        }
    }

    private fun extractDotPathBefore(position: PsiElement): List<String> {
        val chainable = PsiTreeUtil.getParentOfType(position, JsltChainable::class.java) ?: return emptyList()
        val segments = mutableListOf<String>()
        // Collect root key if chainable starts with .ident
        val text = chainable.text
        val rawParts = text.split(".")
            .drop(1) // before first dot
        // Drop the incomplete segment currently being typed
        val completedParts = if (rawParts.isNotEmpty()) rawParts.dropLast(1) else emptyList()
        for (part in completedParts) {
            val clean = part.substringBefore("[").trim().removeSurrounding("\"")
            if (clean.isNotEmpty() && !clean.contains("IntellijIdeaRulezzz")) {
                segments.add(clean)
            }
        }
        return segments
    }

    private fun addImportedFunctionCompletions(
        parameters: CompletionParameters,
        resultSet: CompletionResultSet
    ) {
        val importDeclarations = parameters.originalFile
            .childrenOfType<JsltImportDeclarations>()
            .firstOrNull()
            ?.importDeclarationList
            ?: return

        for (importDecl in importDeclarations) {
            val alias = importDecl.name ?: continue
            val importedFile = importDecl.reference.resolve() as? JsltFile ?: continue
            val exportedFuncs = importedFile.childrenOfType<JsltFunctionDecl>()
            for (funcDecl in exportedFuncs) {
                val funcName = funcDecl.name ?: continue
                val paramCount = funcDecl.functionDeclParamList?.functionDeclParamDeclList?.size ?: 0
                val qualified = "$alias:$funcName"
                val paramText = if (paramCount == 0) "()" else "($paramCount param${if (paramCount > 1) "s" else ""})"
                resultSet.addElement(
                    LookupElementBuilder
                        .create(qualified)
                        .withIcon(AllIcons.Nodes.Method)
                        .withTypeText(importedFile.name, true)
                        .appendTailText(paramText, true)
                        .withInsertHandler(functionInsertHandler(paramCount == 0))
                )
            }
        }
    }

    private fun functionInsertHandler(zeroArgs: Boolean): InsertHandler<LookupElement> {
        return InsertHandler { insertionContext, _ ->
            val editor = insertionContext.editor
            val document = editor.document
            val tailOffset = insertionContext.tailOffset
            val chars = document.charsSequence
            // Avoid duplicating parentheses if already present
            if (tailOffset < chars.length && chars[tailOffset] == '(') {
                editor.caretModel.moveToOffset(tailOffset + 1)
                return@InsertHandler
            }
            document.insertString(tailOffset, "()")
            editor.caretModel.moveToOffset(if (zeroArgs) tailOffset + 2 else tailOffset + 1)
        }
    }
}
