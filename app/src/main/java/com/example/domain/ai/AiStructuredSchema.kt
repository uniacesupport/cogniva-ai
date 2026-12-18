package com.example.domain.ai

import com.google.firebase.ai.type.Schema

/**
 * Single source of truth for structured AI response schemas across Firebase AI Logic (Gemini),
 * Groq Cloud, and Mistral AI. Generates both native Firebase `Schema` definitions and explicit
 * strict JSON contracts for OpenAI-compatible `json_object` completions.
 */
sealed class AiSchemaField {
    abstract val description: String
    abstract val nullable: Boolean

    abstract fun toFirebaseSchema(): Schema
    internal abstract fun renderContract(indent: Int): String

    data class StringField(
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.string(description = description, nullable = nullable)
        override fun renderContract(indent: Int): String {
            val suffix = if (nullable) " | null" else ""
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "string$suffix$note"
        }
    }

    data class BoolField(
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.boolean(description = description, nullable = nullable)
        override fun renderContract(indent: Int): String {
            val suffix = if (nullable) " | null" else ""
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "boolean$suffix$note"
        }
    }

    data class IntField(
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.integer(description = description, nullable = nullable)
        override fun renderContract(indent: Int): String {
            val suffix = if (nullable) " | null" else ""
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "integer$suffix$note"
        }
    }

    data class DoubleField(
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.double(description = description, nullable = nullable)
        override fun renderContract(indent: Int): String {
            val suffix = if (nullable) " | null" else ""
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "number$suffix$note"
        }
    }

    data class EnumField(
        val values: List<String>,
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.enumeration(
            values = values,
            description = description,
            nullable = nullable
        )

        override fun renderContract(indent: Int): String {
            val enumUnion = values.joinToString(" | ") { "\"$it\"" }
            val suffix = if (nullable) " | null" else ""
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "($enumUnion)$suffix$note"
        }
    }

    data class ArrayField(
        val items: AiSchemaField,
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.array(
            items = items.toFirebaseSchema(),
            description = description,
            nullable = nullable
        )

        override fun renderContract(indent: Int): String {
            val note = description.takeIf { it.isNotBlank() }?.let { " // $it" }.orEmpty()
            return "[${items.renderContract(indent + 2)}]$note"
        }
    }

    data class ObjectField(
        val properties: Map<String, AiSchemaField>,
        val optionalProperties: List<String> = emptyList(),
        override val description: String = "",
        override val nullable: Boolean = false
    ) : AiSchemaField() {
        override fun toFirebaseSchema(): Schema = Schema.obj(
            properties = properties.mapValues { (_, v) -> v.toFirebaseSchema() },
            optionalProperties = optionalProperties,
            description = description,
            nullable = nullable
        )

        override fun renderContract(indent: Int): String {
            val pad = " ".repeat(indent)
            val childPad = " ".repeat(indent + 2)
            val optionalSet = optionalProperties.toSet()
            return buildString {
                append("{\n")
                properties.entries.forEachIndexed { idx, (key, value) ->
                    val optMarker = if (key in optionalSet) "?" else ""
                    val comma = if (idx < properties.size - 1) "," else ""
                    append(childPad)
                    append("\"").append(key).append("\"").append(optMarker).append(": ")
                    append(value.renderContract(indent + 2))
                    if (comma.isNotEmpty() && !value.renderContract(indent + 2).contains("//")) {
                        append(comma)
                    }
                    append("\n")
                }
                append(pad).append("}")
            }
        }

        fun toPromptJsonContract(): String = buildString {
            append("RESPONSE FORMAT REQUIREMENT:\n")
            append("Return ONLY a single valid JSON object (no markdown fences, no commentary) matching this exact schema:\n")
            append(renderContract(0))
            append("\nCRITICAL JSON LATEX ESCAPING: Escape every LaTeX backslash inside JSON strings as \\\\ (e.g., \"\\\\frac{a}{b}\", \"\\\\Omega\", \"\\\\rho\").")
        }
    }
}

/**
 * Normalizes raw LLM text responses from reasoning or OpenAI-compatible models into a clean JSON
 * object literal before applying [repairAiLatexJsonEscapes].
 */
internal fun extractRawJsonObject(rawResponse: String): String {
    var source = rawResponse.trim()
    // Strip reasoning tags emitted by DeepSeek / Qwen reasoning models when present
    source = source.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()
    if (source.startsWith("```")) {
        val firstNewline = source.indexOf('\n')
        if (firstNewline != -1) {
            source = source.substring(firstNewline + 1)
        }
        val lastFence = source.lastIndexOf("```")
        if (lastFence != -1) {
            source = source.substring(0, lastFence)
        }
        source = source.trim()
    }
    if (!source.startsWith("{")) {
        val firstBrace = source.indexOf('{')
        val lastBrace = source.lastIndexOf('}')
        if (firstBrace != -1 && lastBrace > firstBrace) {
            source = source.substring(firstBrace, lastBrace + 1)
        }
    }
    return source
}
