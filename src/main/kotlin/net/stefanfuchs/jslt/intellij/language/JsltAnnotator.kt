package net.stefanfuchs.jslt.intellij.language

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import com.intellij.psi.TokenType
import com.intellij.psi.util.childrenOfType
import com.intellij.psi.util.elementType
import com.schibsted.spt.data.jslt.impl.BuiltinFunctions
import net.stefanfuchs.jslt.intellij.language.psi.*


class JsltAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        when (element) {
            is PsiErrorElement -> annotateError(element, holder)
            is JsltVariableUsage -> annotateVariableUsage(element, holder)
            is JsltLetVariableDecl -> annotateLetVariableDecl(element, holder)
            is JsltFunctionName -> annotateFunctionName(element, holder)
            is JsltFunctionDeclNameDecl -> annotateFunctionDeclNameDecl(element, holder)
            is JsltFunctionDeclParamDecl -> annotateFunctionDeclParamDecl(element, holder)
            is JsltImportDeclaration -> annotateImportDecl(element, holder)
            is JsltPair -> annotatePair(element, holder)
            is JsltFunctionCall -> annotateFunctionCall(element, holder)
        }

        // Check for BAD_CHARACTER tokens
        if (element.node.elementType == TokenType.BAD_CHARACTER) {
            holder
                .newAnnotation(HighlightSeverity.ERROR, "Unexpected character: '${element.text}'")
                .create()
        }
    }

    private fun annotateError(element: PsiErrorElement, holder: AnnotationHolder) {
        val errorDesc = element.errorDescription
        // Provide more meaningful error messages
        val message = when {
            errorDesc.contains("expected") -> {
                // Try to improve the message
                errorDesc.replace("IDENT", "identifier")
                    .replace("LPAREN", "'('")
                    .replace("RPAREN", "')'")
                    .replace("LBRACE", "'{'")
                    .replace("RBRACE", "'}'")
                    .replace("LBRACKET", "'['")
                    .replace("RBRACKET", "']'")
                    .replace("COMMA", "','")
                    .replace("COLON", "':'")
                    .replace("SEMICOLON", "';'")
            }
            else -> errorDesc
        }
        
        holder
            .newAnnotation(HighlightSeverity.ERROR, message)
            .create()
    }

    private fun annotateVariableUsage(element: JsltVariableUsage, holder: AnnotationHolder) {
        val varDecl = element.reference.resolve()
        if (varDecl == null) {
            val varName = element.name ?: element.text.removePrefix("$")
            holder.newAnnotation(HighlightSeverity.WARNING, "Unknown variable")
                .withFix(CreateLetVariableQuickFix(varName))
                .create()
        } else if (varDecl.elementType == JsltTypes.FUNCTION_DECL_PARAM_DECL) {
            holder
                .newAnnotation(HighlightSeverity.INFORMATION, "Function parameter")
                .range(element.textRange)
                .textAttributes(JsltSyntaxHighlighter.PARAMETER)
                .create()
        } else {
            val letAssignment = varDecl.parent
            if (letAssignment.parent !is JsltFile) {
                holder
                    .newAnnotation(HighlightSeverity.INFORMATION, "Local variable")
                    .range(element.textRange)
                    .textAttributes(JsltSyntaxHighlighter.LOCAL_VARIABLE)
                    .create()
            }
        }
    }

    private fun annotateLetVariableDecl(element: JsltLetVariableDecl, holder: AnnotationHolder) {
        val letAssignment = element.parent
        val nameCount = letAssignment.parent.childrenOfType<JsltLetAssignment>().count { it.name == element.name }
        if (nameCount > 1) {
            holder
                .newAnnotation(HighlightSeverity.ERROR, "Duplicate variable declaration")
                .create()
        } else {
            // Check if variable is unused
            if (!isVariableUsed(element)) {
                holder
                    .newAnnotation(HighlightSeverity.WARNING, "Unused variable '${element.name}'")
                    .withFix(RemoveUnusedElementQuickFix("Remove unused variable '${element.name}'", letAssignment))
                    .create()
            }
        }
    }

    private fun annotateFunctionName(element: JsltFunctionName, holder: AnnotationHolder) {
        val funcDecl = element.reference.resolve()
        if (funcDecl !is JsltFunctionDeclNameDecl) {
            val funcName = element.name ?: ""
            // Check if it's a built-in function (from JSLT library or our documentation)
            val isBuiltinFromLibrary = funcName in BuiltinFunctions.functions.keys
            val isDocumented = JsltBuiltinFunctionDocumentation.getDocumentation(funcName) != null
            
            if (isBuiltinFromLibrary || isDocumented) {
                val doc = JsltBuiltinFunctionDocumentation.getDocumentation(funcName) ?: "Built-in function"
                holder
                    .newAnnotation(HighlightSeverity.INFORMATION, doc)
                    .range(element.textRange)
                    .textAttributes(JsltSyntaxHighlighter.BUILDIN_FUNCTION_NAME)
                    .create()
            } else {
                if (element.firstChild.elementType == JsltTypes.IDENT) {
                    val funcCall = element.parent as? JsltFunctionCall
                    val argCount = funcCall?.exprList?.size ?: 0
                    val funcNameStr = element.name ?: ""
                    val builder = holder.newAnnotation(HighlightSeverity.WARNING, "Undefined function")
                    if (funcNameStr.isNotEmpty()) {
                        builder.withFix(CreateFunctionQuickFix(funcNameStr, argCount))
                    }
                    builder.create()
                } else {
                    val importAlias = element.importAlias
                    val importDecl = element
                        .containingFile
                        .childrenOfType<JsltImportDeclarations>()
                        .firstOrNull()
                        ?.importDeclarationList
                        ?.firstOrNull { it.name == importAlias }
                    if (importDecl == null) {
                        holder
                            .newAnnotation(HighlightSeverity.ERROR, "Undefined import alias $importAlias")
                            .create()
                    } else {
                        val importedFile = importDecl.node.findChildByType(JsltTypes.IMPORT_FILE_STRING)?.text
                        holder
                            .newAnnotation(HighlightSeverity.ERROR, "Function not found in imported file $importedFile")
                            .create()
                    }
                }

            }
        }
    }

    private fun annotateFunctionDeclNameDecl(element: JsltFunctionDeclNameDecl, holder: AnnotationHolder) {
        val nameCount = element.containingFile.childrenOfType<JsltFunctionDecl>().count { it.name == element.name }
        if (nameCount > 1) {
            holder.newAnnotation(HighlightSeverity.ERROR, "Duplicate function declaration").create()
        } else {
            // Check if function is unused
            if (!isFunctionUsed(element)) {
                val funcDecl = element.parent
                val builder = holder
                    .newAnnotation(HighlightSeverity.WARNING, "Unused function '${element.name}'")
                if (funcDecl != null) {
                    builder.withFix(RemoveUnusedElementQuickFix("Remove unused function '${element.name}'", funcDecl))
                }
                builder.create()
            }
        }
    }

    private fun annotateFunctionDeclParamDecl(element: JsltFunctionDeclParamDecl, holder: AnnotationHolder) {
        val paramNameCount = (element.parent as JsltFunctionDeclParamList)
            .functionDeclParamDeclList
            .count { it.name == element.name }
        if (paramNameCount > 1) {
            holder.newAnnotation(HighlightSeverity.ERROR, "Duplicate parameter declaration").create()
        } else {
            // Check if parameter is unused
            if (!isParameterUsed(element)) {
                holder
                    .newAnnotation(HighlightSeverity.WARNING, "Unused parameter '${element.name}'")
                    .create()
            }
        }
    }

    private fun annotateImportDecl(element: JsltImportDeclaration, holder: AnnotationHolder) {
        val resolvedFile = element.reference.resolve() as? JsltFile
        if (resolvedFile == null) {
            holder
                .newAnnotation(HighlightSeverity.ERROR, "Referenced import file not found!")
                .range(element.reference.absoluteRange)
                .create()
        } else if (hasCircularImport(element.containingFile as? JsltFile, resolvedFile)) {
            holder
                .newAnnotation(HighlightSeverity.ERROR, "Circular import detected")
                .range(element.reference.absoluteRange)
                .create()
        }
        val aliasCount = element.parent.children.count { (it as JsltImportDeclaration).name == element.name }
        if (aliasCount > 1) {
            holder
                .newAnnotation(HighlightSeverity.ERROR, "Duplicate import alias")
                .range(element.nameIdentifier!!.textRange)
                .create()
        } else {
            // Check if import alias is unused
            if (!isImportAliasUsed(element)) {
                holder
                    .newAnnotation(HighlightSeverity.WARNING, "Unused import alias '${element.name}'")
                    .range(element.nameIdentifier!!.textRange)
                    .withFix(RemoveUnusedElementQuickFix("Remove unused import '${element.name}'", element))
                    .create()
            }
        }
    }

    private fun hasCircularImport(origin: JsltFile?, target: JsltFile): Boolean {
        if (origin == null) return false
        if (origin == target) return true
        val visited = mutableSetOf<JsltFile>(origin)
        val queue = ArrayDeque<JsltFile>()
        queue.add(target)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!visited.add(current)) continue
            val imports = current.childrenOfType<JsltImportDeclarations>()
                .firstOrNull()
                ?.importDeclarationList
                .orEmpty()
            for (imp in imports) {
                val next = imp.reference.resolve() as? JsltFile ?: continue
                if (next == origin) return true
                if (next !in visited) queue.add(next)
            }
        }
        return false
    }

    private fun annotatePair(element: JsltPair, holder: AnnotationHolder) {
        val elemParent = element.parent
        if (elemParent is JsltPairs) {
            val keyCount = elemParent
                .pairList
                .map { it.exprList.first().text }
                .count { it == element.exprList.first().text }
            if (keyCount > 1) {
                holder
                    .newAnnotation(HighlightSeverity.ERROR, "Duplicate key")
                    .range(element.exprList.first().textRange)
                    .create()
            }
        }
    }

    private fun annotateFunctionCall(element: JsltFunctionCall, holder: AnnotationHolder) {
        val functionName = element.functionName
        val funcDecl = functionName.reference.resolve()
        val callArgCount = element.exprList.size
        
        // Check if it's a user-defined function (not a built-in)
        if (funcDecl is JsltFunctionDeclNameDecl) {
            val functionDecl = funcDecl.parent as? JsltFunctionDecl
            if (functionDecl != null) {
                val declaredParamCount = functionDecl.functionDeclParamList?.functionDeclParamDeclList?.size ?: 0
                
                if (declaredParamCount != callArgCount) {
                    holder
                        .newAnnotation(
                            HighlightSeverity.ERROR, 
                            "Function '${functionName.name}' expects $declaredParamCount parameter(s), but $callArgCount provided"
                        )
                        .range(element.textRange)
                        .create()
                }
            }
        } else {
            // Check built-in functions via unified JsltBuiltinFunctions registry
            val funcName = functionName.name ?: return
            val spec = JsltBuiltinFunctions.getSpec(funcName)
            if (spec != null && !spec.arity.isValid(callArgCount)) {
                holder
                    .newAnnotation(HighlightSeverity.ERROR, spec.arity.errorMessage(funcName, callArgCount))
                    .range(element.textRange)
                    .create()
            }
        }
    }

    private fun isVariableUsed(variableDecl: JsltLetVariableDecl): Boolean {
        val varName = variableDecl.name ?: return true
        val file = variableDecl.containingFile
        
        var isUsed = false
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is JsltVariableUsage && element.name == varName) {
                    val resolved = element.reference.resolve()
                    if (resolved == variableDecl) {
                        isUsed = true
                        stopWalking()
                    }
                }
                super.visitElement(element)
            }
        })
        
        return isUsed
    }

    private fun isFunctionUsed(functionDecl: JsltFunctionDeclNameDecl): Boolean {
        val funcName = functionDecl.name ?: return true
        val file = functionDecl.containingFile
        
        var isUsed = false
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is JsltFunctionName && element.name == funcName) {
                    val resolved = element.reference.resolve()
                    if (resolved == functionDecl) {
                        isUsed = true
                        stopWalking()
                    }
                }
                super.visitElement(element)
            }
        })
        
        return isUsed
    }

    private fun isParameterUsed(paramDecl: JsltFunctionDeclParamDecl): Boolean {
        val paramName = paramDecl.name ?: return true
        val functionDecl = paramDecl.parent?.parent as? JsltFunctionDecl ?: return true
        
        var isUsed = false
        functionDecl.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is JsltVariableUsage && element.name == paramName) {
                    val resolved = element.reference.resolve()
                    if (resolved == paramDecl) {
                        isUsed = true
                        stopWalking()
                    }
                }
                super.visitElement(element)
            }
        })
        
        return isUsed
    }

    private fun isImportAliasUsed(importDecl: JsltImportDeclaration): Boolean {
        val aliasName = importDecl.name ?: return true
        val file = importDecl.containingFile
        
        var isUsed = false
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is JsltFunctionName && element.importAlias == aliasName) {
                    isUsed = true
                    stopWalking()
                }
                super.visitElement(element)
            }
        })
        
        return isUsed
    }

}
