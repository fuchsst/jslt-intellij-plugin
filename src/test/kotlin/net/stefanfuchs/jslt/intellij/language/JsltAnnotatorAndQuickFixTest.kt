package net.stefanfuchs.jslt.intellij.language

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class JsltAnnotatorAndQuickFixTest : BasePlatformTestCase() {

    fun testValidJsltHasNoErrorsOrWarnings() {
        myFixture.configureByText(
            "valid.jslt",
            """
            let greeting = "Hello"
            def greet(name)
              ${'$'}greeting + ", " + ${'$'}name

            {
              "message": greet(.user.name),
              "count": size(.items)
            }
            """.trimIndent()
        )
        myFixture.checkHighlighting(false, false, true)
    }

    fun testUnusedVariableWarningAndQuickFix() {
        myFixture.configureByText(
            "unused.jslt",
            """
            let <warning descr="Unused variable 'unused'"><caret>unused</warning> = 42
            {"ok": true}
            """.trimIndent()
        )
        myFixture.checkHighlighting(true, false, false)

        val fix = myFixture.findSingleIntention("Remove unused variable 'unused'")
        myFixture.launchAction(fix)
        myFixture.checkResult("""{"ok": true}""".trimIndent())
    }

    fun testBuiltinArityError() {
        myFixture.configureByText(
            "arity.jslt",
            """
            {"len": <error descr="Function 'size' expects 1 parameter(s), but 2 provided">size(.a, .b)</error>}
            """.trimIndent()
        )
        myFixture.checkHighlighting(true, false, false)
    }

    fun testCircularImportError() {
        myFixture.addFileToProject("b.jslt", """import "a.jslt" as a""")
        myFixture.configureByText(
            "a.jslt",
            """import "<error descr="Circular import detected">b.jslt</error>" as <warning descr="Unused import alias 'b'">b</warning>"""
        )
        myFixture.checkHighlighting(true, false, false)
    }
}
