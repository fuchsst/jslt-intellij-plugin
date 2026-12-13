package net.stefanfuchs.jslt.intellij.language

/**
 * Single source of truth for JSLT built-in function metadata:
 * signatures, parameter lists, arity rules, and documentation.
 * Based on https://github.com/schibsted/jslt/blob/master/functions.md
 */
object JsltBuiltinFunctions {

    data class ParamSpec(
        val name: String,
        val optional: Boolean = false,
        val variadic: Boolean = false
    ) {
        fun display(): String = buildString {
            if (variadic) append("...")
            append(name)
            if (optional) append("?")
        }
    }

    sealed class ArityRule {
        abstract fun isValid(count: Int): Boolean
        abstract fun errorMessage(funcName: String, actualCount: Int): String

        data class Fixed(val count: Int) : ArityRule() {
            override fun isValid(count: Int) = count == this.count
            override fun errorMessage(funcName: String, actualCount: Int) =
                "Function '$funcName' expects $count parameter(s), but $actualCount provided"
        }

        data class Range(val min: Int, val max: Int) : ArityRule() {
            override fun isValid(count: Int) = count in min..max
            override fun errorMessage(funcName: String, actualCount: Int) =
                "Function '$funcName' expects $min-$max parameter(s), but $actualCount provided"
        }

        data class Variadic(val minParams: Int) : ArityRule() {
            override fun isValid(count: Int) = count >= minParams
            override fun errorMessage(funcName: String, actualCount: Int) =
                "Function '$funcName' requires at least $minParams parameter(s), but $actualCount provided"
        }

        data class Specific(val allowedCounts: Set<Int>) : ArityRule() {
            override fun isValid(count: Int) = count in allowedCounts
            override fun errorMessage(funcName: String, actualCount: Int): String {
                val countsStr = allowedCounts.sorted().joinToString(" or ")
                return "Function '$funcName' expects $countsStr parameter(s), but $actualCount provided"
            }
        }
    }

    data class BuiltinFunctionSpec(
        val name: String,
        val category: String,
        val params: List<ParamSpec>,
        val returnType: String,
        val arity: ArityRule,
        val description: String,
        val example: String? = null
    ) {
        val signature: String
            get() = "$name(${params.joinToString(", ") { it.display() }}) -> $returnType"

        val hasZeroArgsOnly: Boolean
            get() = arity is ArityRule.Fixed && arity.count == 0
    }

    private val specs: List<BuiltinFunctionSpec> = listOf(
        // General
        BuiltinFunctionSpec(
            "contains", "General",
            listOf(ParamSpec("element"), ParamSpec("sequence")), "boolean", ArityRule.Fixed(2),
            "True if element is contained in sequence (array, string, or object).",
            """contains("a", ["a", "b"]) // true"""
        ),
        BuiltinFunctionSpec(
            "size", "General",
            listOf(ParamSpec("sequence")), "integer", ArityRule.Fixed(1),
            "Returns the number of elements in the sequence (array, object, or string).",
            """size([1, 2, 3]) // 3"""
        ),
        BuiltinFunctionSpec(
            "error", "General",
            listOf(ParamSpec("message")), "nothing", ArityRule.Fixed(1),
            "Halts the transform with an error message.",
            """error("Missing required field")"""
        ),
        BuiltinFunctionSpec(
            "fallback", "General",
            listOf(ParamSpec("arg1"), ParamSpec("arg2", variadic = true)), "value", ArityRule.Variadic(1),
            "Returns the first argument that is not null, [], or {}.",
            """fallback(.nickname, .name, "anonymous")"""
        ),
        BuiltinFunctionSpec(
            "min", "General",
            listOf(ParamSpec("arg1"), ParamSpec("arg2")), "value", ArityRule.Fixed(2),
            "Returns the argument that compares as the smallest."
        ),
        BuiltinFunctionSpec(
            "max", "General",
            listOf(ParamSpec("arg1"), ParamSpec("arg2")), "value", ArityRule.Fixed(2),
            "Returns the argument that compares as the largest."
        ),

        // Numeric
        BuiltinFunctionSpec(
            "is-number", "Numeric",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the argument is a number."
        ),
        BuiltinFunctionSpec(
            "is-integer", "Numeric",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the argument is an integral number."
        ),
        BuiltinFunctionSpec(
            "is-decimal", "Numeric",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the argument is a floating-point number."
        ),
        BuiltinFunctionSpec(
            "number", "Numeric",
            listOf(ParamSpec("value"), ParamSpec("fallback", optional = true)), "integer|float", ArityRule.Range(1, 2),
            "Converts the argument into a number, if possible, or returns fallback."
        ),
        BuiltinFunctionSpec(
            "round", "Numeric",
            listOf(ParamSpec("float")), "integer", ArityRule.Fixed(1),
            "Rounds its argument to the nearest integer."
        ),
        BuiltinFunctionSpec(
            "floor", "Numeric",
            listOf(ParamSpec("float")), "integer", ArityRule.Fixed(1),
            "Rounds its argument to the nearest integer equal to or less than float."
        ),
        BuiltinFunctionSpec(
            "ceiling", "Numeric",
            listOf(ParamSpec("float")), "integer", ArityRule.Fixed(1),
            "Rounds its argument to the nearest integer equal to or greater than float."
        ),
        BuiltinFunctionSpec(
            "random", "Numeric",
            emptyList(), "float", ArityRule.Fixed(0),
            "Returns a random number between 0.0 (inclusive) and 1.0 (exclusive)."
        ),
        BuiltinFunctionSpec(
            "sum", "Numeric",
            listOf(ParamSpec("array")), "number", ArityRule.Fixed(1),
            "Returns the sum of all numeric values in the array."
        ),
        BuiltinFunctionSpec(
            "mod", "Numeric",
            listOf(ParamSpec("a"), ParamSpec("d")), "integer", ArityRule.Fixed(2),
            "Returns the result of a mod d (the remainder of integer division)."
        ),
        BuiltinFunctionSpec(
            "hash-int", "Numeric",
            listOf(ParamSpec("value")), "integer", ArityRule.Fixed(1),
            "Computes a hash code for the input and returns it as an integer."
        ),

        // String
        BuiltinFunctionSpec(
            "is-string", "String",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the argument is a string."
        ),
        BuiltinFunctionSpec(
            "string", "String",
            listOf(ParamSpec("value")), "string", ArityRule.Fixed(1),
            "Converts the value to a string representation."
        ),
        BuiltinFunctionSpec(
            "test", "String",
            listOf(ParamSpec("input"), ParamSpec("regexp")), "boolean", ArityRule.Fixed(2),
            "True iff the regexp matches the input string."
        ),
        BuiltinFunctionSpec(
            "capture", "String",
            listOf(ParamSpec("input"), ParamSpec("regexp")), "object", ArityRule.Fixed(2),
            "Captures named groups from the regexp match into an object."
        ),
        BuiltinFunctionSpec(
            "split", "String",
            listOf(ParamSpec("input"), ParamSpec("regexp")), "array", ArityRule.Fixed(2),
            "Splits the input string on the regexp into an array of strings."
        ),
        BuiltinFunctionSpec(
            "join", "String",
            listOf(ParamSpec("array"), ParamSpec("separator")), "string", ArityRule.Fixed(2),
            "Joins the array of values into a single string with separator."
        ),
        BuiltinFunctionSpec(
            "lowercase", "String",
            listOf(ParamSpec("string")), "string", ArityRule.Fixed(1),
            "Converts the string to lowercase."
        ),
        BuiltinFunctionSpec(
            "uppercase", "String",
            listOf(ParamSpec("string")), "string", ArityRule.Fixed(1),
            "Converts the string to uppercase."
        ),
        BuiltinFunctionSpec(
            "sha256-hex", "String",
            listOf(ParamSpec("string")), "string", ArityRule.Fixed(1),
            "Computes SHA-256 hash of the string and returns it as hex."
        ),
        BuiltinFunctionSpec(
            "starts-with", "String",
            listOf(ParamSpec("tested"), ParamSpec("prefix")), "boolean", ArityRule.Fixed(2),
            "True iff tested starts with prefix."
        ),
        BuiltinFunctionSpec(
            "ends-with", "String",
            listOf(ParamSpec("tested"), ParamSpec("suffix")), "boolean", ArityRule.Fixed(2),
            "True iff tested ends with suffix."
        ),
        BuiltinFunctionSpec(
            "from-json", "String",
            listOf(ParamSpec("string"), ParamSpec("fallback", optional = true)), "value", ArityRule.Range(1, 2),
            "Parses a JSON string into a value, or returns fallback on parse failure."
        ),
        BuiltinFunctionSpec(
            "to-json", "String",
            listOf(ParamSpec("value")), "string", ArityRule.Fixed(1),
            "Serializes value into a JSON string."
        ),
        BuiltinFunctionSpec(
            "replace", "String",
            listOf(ParamSpec("value"), ParamSpec("regexp"), ParamSpec("out")), "string", ArityRule.Fixed(3),
            "Replaces matches of regexp in value with out."
        ),
        BuiltinFunctionSpec(
            "trim", "String",
            listOf(ParamSpec("string")), "string", ArityRule.Fixed(1),
            "Removes leading and trailing whitespace from string."
        ),
        BuiltinFunctionSpec(
            "uuid", "String",
            listOf(ParamSpec("msb", optional = true), ParamSpec("lsb", optional = true)), "string", ArityRule.Specific(setOf(0, 2)),
            "Generates a random UUID (0 args) or a UUID from two long values (2 args)."
        ),

        // Boolean
        BuiltinFunctionSpec(
            "boolean", "Boolean",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "Converts the value to a boolean."
        ),
        BuiltinFunctionSpec(
            "not", "Boolean",
            listOf(ParamSpec("boolean")), "boolean", ArityRule.Fixed(1),
            "Returns the logical negation of the boolean."
        ),
        BuiltinFunctionSpec(
            "is-boolean", "Boolean",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the value is a boolean."
        ),

        // Object
        BuiltinFunctionSpec(
            "is-object", "Object",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the value is an object."
        ),
        BuiltinFunctionSpec(
            "get-key", "Object",
            listOf(ParamSpec("object"), ParamSpec("key"), ParamSpec("fallback", optional = true)), "value", ArityRule.Range(2, 3),
            "Gets the value for key from object, or fallback (default null) if not found."
        ),

        // Array
        BuiltinFunctionSpec(
            "array", "Array",
            listOf(ParamSpec("value")), "array", ArityRule.Fixed(1),
            "Converts the value to an array."
        ),
        BuiltinFunctionSpec(
            "is-array", "Array",
            listOf(ParamSpec("value")), "boolean", ArityRule.Fixed(1),
            "True iff the value is an array."
        ),
        BuiltinFunctionSpec(
            "flatten", "Array",
            listOf(ParamSpec("array")), "array", ArityRule.Fixed(1),
            "Flattens nested arrays into a single-level array."
        ),
        BuiltinFunctionSpec(
            "all", "Array",
            listOf(ParamSpec("array")), "boolean", ArityRule.Fixed(1),
            "True iff all values in array are truthy."
        ),
        BuiltinFunctionSpec(
            "any", "Array",
            listOf(ParamSpec("array")), "boolean", ArityRule.Fixed(1),
            "True iff any value in array is truthy."
        ),
        BuiltinFunctionSpec(
            "zip", "Array",
            listOf(ParamSpec("array1"), ParamSpec("array2")), "array", ArityRule.Fixed(2),
            "Combines two arrays element-wise into pairs."
        ),
        BuiltinFunctionSpec(
            "zip-with-index", "Array",
            listOf(ParamSpec("array")), "array", ArityRule.Fixed(1),
            "Adds index to each element, creating {\"index\": i, \"value\": v} objects."
        ),
        BuiltinFunctionSpec(
            "index-of", "Array",
            listOf(ParamSpec("array"), ParamSpec("value")), "integer", ArityRule.Fixed(2),
            "Returns the index of value in array, or -1 if not found."
        ),

        // Time
        BuiltinFunctionSpec(
            "now", "Time",
            emptyList(), "double", ArityRule.Fixed(0),
            "Returns current time as seconds since Unix epoch."
        ),
        BuiltinFunctionSpec(
            "parse-time", "Time",
            listOf(ParamSpec("time"), ParamSpec("format"), ParamSpec("fallback", optional = true)), "double", ArityRule.Range(2, 3),
            "Parses time string according to format into seconds since epoch."
        ),
        BuiltinFunctionSpec(
            "format-time", "Time",
            listOf(ParamSpec("timestamp"), ParamSpec("format"), ParamSpec("timezone", optional = true)), "string", ArityRule.Range(2, 3),
            "Formats timestamp (seconds since epoch) using format and optional timezone."
        ),

        // URL
        BuiltinFunctionSpec(
            "parse-url", "URL",
            listOf(ParamSpec("url")), "object", ArityRule.Fixed(1),
            "Parses a URL string into an object with scheme, host, port, path, query, fragment."
        )
    )

    private val byName: Map<String, BuiltinFunctionSpec> = specs.associateBy { it.name }

    fun getSpec(name: String): BuiltinFunctionSpec? = byName[name]

    fun getAllSpecs(): List<BuiltinFunctionSpec> = specs

    fun getAllFunctionNames(): Set<String> = byName.keys
}
