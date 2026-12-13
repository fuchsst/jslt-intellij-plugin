package net.stefanfuchs.jslt.intellij.language.execution

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.ex.temp.TempFileSystem
import com.schibsted.spt.data.jslt.JsltException
import com.schibsted.spt.data.jslt.Parser
import com.schibsted.spt.data.jslt.ResourceResolver
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.io.StringReader
import java.nio.charset.StandardCharsets

/**
 * Shared JSLT compilation & execution helper with relative import resolution
 * and JSON path inspection for completion.
 */
object JsltRunner {

    private val objectMapper = JsonMapper.builder().build()

    sealed class ExecutionResult {
        data class Success(val formattedJson: String, val elapsedMs: Long) : ExecutionResult()
        data class Failure(val errorType: String, val message: String) : ExecutionResult()
    }

    fun execute(jsltText: String, jsonText: String, jsltFile: VirtualFile? = null): ExecutionResult {
        if (jsltText.isBlank()) {
            return ExecutionResult.Failure("ValidationError", "JSLT transformation cannot be empty.")
        }
        if (jsonText.isBlank()) {
            return ExecutionResult.Failure("ValidationError", "JSON input cannot be empty.")
        }

        val start = System.currentTimeMillis()
        return try {
            val baseDir = jsltFile?.parent
            val parser = Parser(StringReader(jsltText))
                .withSource(jsltFile?.name ?: "<inline>")
                .withResourceResolver(createResourceResolver(baseDir))
            val expr = parser.compile()
            val inputNode = objectMapper.readTree(jsonText)
            val resultNode = expr.apply(inputNode)
            val pretty = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(resultNode)
            ExecutionResult.Success(pretty, System.currentTimeMillis() - start)
        } catch (e: JsltException) {
            ExecutionResult.Failure("JsltException", e.message ?: "JSLT evaluation failed")
        } catch (e: Exception) {
            ExecutionResult.Failure(e.javaClass.simpleName, e.message ?: "Unexpected error")
        }
    }

    private fun createResourceResolver(baseDir: VirtualFile?): ResourceResolver {
        return ResourceResolver { resourcePath ->
            if (baseDir != null) {
                val resolvedVf = baseDir.findFileByRelativePath(resourcePath)
                if (resolvedVf != null && resolvedVf.exists()) {
                    return@ResourceResolver InputStreamReader(resolvedVf.inputStream, StandardCharsets.UTF_8)
                }
                val ioFile = File(baseDir.path, resourcePath)
                if (ioFile.isFile) {
                    return@ResourceResolver ioFile.reader(StandardCharsets.UTF_8)
                }
            }
            val resourceStream = JsltRunner::class.java.classLoader.getResourceAsStream(resourcePath)
                ?: throw JsltException("Cannot resolve JSLT import: '$resourcePath'")
            InputStreamReader(resourceStream, StandardCharsets.UTF_8)
        }
    }

    /**
     * Reads the paired JSON file (if any) and returns field names at the given dot-separated path.
     * For example, path = ["user", "address"] returns keys of root["user"]["address"].
     * If an array is encountered along the path, inspects its first element.
     */
    fun getJsonKeysAtPath(jsonFilePath: String, pathSegments: List<String>): List<String> {
        val vf = LocalFileSystem.getInstance().findFileByPath(jsonFilePath)
            ?: TempFileSystem.getInstance().findFileByPath(jsonFilePath)
            ?: return emptyList()
        return getJsonKeysAtPath(vf, pathSegments)
    }

    fun getJsonKeysAtPath(vf: VirtualFile, pathSegments: List<String>): List<String> {
        return try {
            val cachedDoc = FileDocumentManager.getInstance().getCachedDocument(vf)
            val root = if (cachedDoc != null) {
                objectMapper.readTree(cachedDoc.text)
            } else {
                vf.inputStream.use { objectMapper.readTree(it) }
            } ?: return emptyList()
            var current: JsonNode? = root
            for (segment in pathSegments) {
                current = when {
                    current == null -> null
                    current.isArray && current.size() > 0 -> current.get(0)?.get(segment)
                    current.isObject -> current.get(segment)
                    else -> null
                }
            }
            if (current != null && current.isArray && current.size() > 0) {
                current = current.get(0)
            }
            if (current != null && current.isObject) {
                current.propertyNames().toList()
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
