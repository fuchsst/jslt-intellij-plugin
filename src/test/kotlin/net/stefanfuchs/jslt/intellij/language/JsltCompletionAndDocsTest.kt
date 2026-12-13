package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.documentation.DocumentationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class JsltCompletionAndDocsTest : BasePlatformTestCase() {

    fun testBuiltinFunctionCompletionInsertsParentheses() {
        myFixture.configureByText("comp.jslt", """{"v": lowerc<caret>}""")
        myFixture.completeBasic()
        myFixture.checkResult("""{"v": lowercase(<caret>)}""")
    }

    fun testImportedFunctionCompletion() {
        myFixture.addFileToProject(
            "utils.jslt",
            """
            def format-id(id)
              "ID-" + string(${'$'}id)
            """.trimIndent()
        )
        myFixture.configureByText(
            "main.jslt",
            """
            import "utils.jslt" as u
            {"id": u:form<caret>}
            """.trimIndent()
        )
        myFixture.completeBasic()
        myFixture.checkResult(
            """
            import "utils.jslt" as u
            {"id": u:format-id(<caret>)}
            """.trimIndent()
        )
    }

    fun testDocumentationProviderForUserFunction() {
        myFixture.configureByText(
            "docs.jslt",
            """
            // Formats a user display name.
            def format-user(name)
              trim(${'$'}name)

            {"name": form<caret>at-user(.name)}
            """.trimIndent()
        )
        val elementAtCaret = myFixture.file.findElementAt(myFixture.caretOffset)
        val originalElement = elementAtCaret
        val targetElement = DocumentationManager.getInstance(project)
            .findTargetElement(myFixture.editor, myFixture.file, elementAtCaret)
        val doc = JsltDocumentationProvider().generateDoc(targetElement, originalElement)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Formats a user display name."))
        assertTrue(doc.contains("def format-user(name)"))
    }

    fun testRenameVariable() {
        myFixture.configureByText(
            "rename.jslt",
            """
            let oldName = "x"
            {"val": ${'$'}old<caret>Name}
            """.trimIndent()
        )
        myFixture.renameElementAtCaret("newName")
        myFixture.checkResult(
            """
            let newName = "x"
            {"val": ${'$'}newName}
            """.trimIndent()
        )
    }
}
