package com.pranaflow.abhyas.data.repositories

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ContentManifest(
    val version: String,
    val items: List<ContentManifestEntry> = emptyList(),
)

@Serializable
data class ContentManifestEntry(
    val id: String,
    val type: String, // mantra | lesson | practice_instruction | invocation
    val language: String,
    @SerialName("tradition_tags") val traditionTags: List<String> = emptyList(),
    val status: String, // placeholder | draft | teacher_approved
    val reviewer: String? = null,
    @SerialName("content_path") val contentPath: String,
)

data class ContentDocumentItem(
    val entry: ContentManifestEntry,
    val title: String,
    val body: String,
    val isPendingReview: Boolean,
)

/**
 * Loads teacher-supplied content manifest & enforces FR-CM-02:
 * pilot builds only surface `teacher_approved` content; dev builds mark unapproved items clearly.
 */
class ContentRepository(
    private val assetReader: (String) -> String?,
    val pilotMode: Boolean = false,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun loadManifest(): ContentManifest {
        val raw = assetReader("content/manifest.json") ?: return ContentManifest(version = "0.1.0")
        return runCatching { json.decodeFromString<ContentManifest>(raw) }
            .getOrDefault(ContentManifest(version = "0.1.0"))
    }

    fun getAvailableItems(tradition: String = "all"): List<ContentManifestEntry> {
        val all = loadManifest().items
        val traditionFiltered = all.filter { entry ->
            "all" in entry.traditionTags || entry.traditionTags.any { it.equals(tradition, ignoreCase = true) }
        }
        return if (pilotMode) {
            traditionFiltered.filter { it.status == "teacher_approved" }
        } else {
            traditionFiltered
        }
    }

    fun loadItemRaw(entry: ContentManifestEntry): String {
        if (pilotMode && entry.status != "teacher_approved") {
            return "[CONTENT PENDING – TEACHER REVIEW]"
        }
        val normalizedPath = entry.contentPath.removePrefix("/")
        return assetReader(normalizedPath) ?: "[CONTENT PENDING – TEACHER REVIEW]"
    }

    fun loadAvailableDocuments(tradition: String = "all"): List<ContentDocumentItem> =
        getAvailableItems(tradition).map { entry ->
            val raw = loadItemRaw(entry)
            parseDocument(entry, raw)
        }

    private fun parseDocument(
        entry: ContentManifestEntry,
        raw: String,
    ): ContentDocumentItem {
        val fallbackTitle = entry.id
            .split('_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }
            .ifBlank { entry.id }

        val trimmed = raw.trim()
        val (title, body) = when {
            trimmed.startsWith("{") -> parseJsonDocument(trimmed, fallbackTitle)
            entry.contentPath.endsWith(".md", ignoreCase = true) -> parseMarkdownDocument(trimmed, fallbackTitle)
            else -> fallbackTitle to trimmed
        }

        val pending = entry.status != "teacher_approved" ||
            body.contains("CONTENT PENDING", ignoreCase = true)

        return ContentDocumentItem(
            entry = entry,
            title = title,
            body = body.ifBlank { "[CONTENT PENDING – TEACHER REVIEW]" },
            isPendingReview = pending,
        )
    }

    private fun parseJsonDocument(
        raw: String,
        fallbackTitle: String,
    ): Pair<String, String> = runCatching {
        val obj: JsonObject = json.parseToJsonElement(raw).jsonObject
        val title = listOf("title", "practice", "name")
            .firstNotNullOfOrNull { key ->
                obj[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }
            ?.let { rawTitle ->
                if (rawTitle == rawTitle.lowercase()) {
                    rawTitle.split('_')
                        .filter { it.isNotBlank() }
                        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }
                } else {
                    rawTitle
                }
            }
            ?: fallbackTitle

        val orderedKeys = listOf(
            "sanskrit" to "Sanskrit",
            "transliteration" to "Transliteration",
            "text" to "",
            "instruction" to "Practice",
            "body" to "",
            "content" to "",
            "meaning" to "Meaning",
        )
        val sections = mutableListOf<String>()
        val seenValues = mutableSetOf<String>()

        orderedKeys.forEach { (key, label) ->
            val value = obj[key]?.let { elem ->
                runCatching { elem.jsonPrimitive.contentOrNull }.getOrNull()
            }?.trim()
            if (!value.isNullOrBlank() && seenValues.add(value)) {
                sections += if (label.isEmpty()) value else "$label:\n$value"
            }
        }

        val stepsArr = obj["steps"] as? JsonArray
        if (stepsArr != null && stepsArr.isNotEmpty()) {
            val stepLines = stepsArr.mapIndexedNotNull { idx, elem ->
                val text = runCatching { elem.jsonPrimitive.contentOrNull }.getOrNull()?.trim()
                if (text.isNullOrBlank()) null else "${idx + 1}. $text"
            }
            if (stepLines.isNotEmpty()) {
                sections += "Steps:\n" + stepLines.joinToString("\n")
            }
        }

        val entriesArr = obj["entries"] as? JsonArray
        if (entriesArr != null && entriesArr.isNotEmpty()) {
            val entryBlocks = entriesArr.mapNotNull { elem ->
                runCatching { elem.jsonObject }.getOrNull()?.let { item ->
                    val name = item["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val skt = item["sanskrit"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val tr = item["transliteration"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val mean = item["meaning"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    listOf(name, skt, tr, mean).filter { it.isNotBlank() }.joinToString("\n")
                }?.takeIf { it.isNotBlank() }
            }
            if (entryBlocks.isNotEmpty()) {
                sections += entryBlocks.joinToString("\n\n")
            }
        }

        val body = when {
            sections.size == 1 && seenValues.size == 1 && stepsArr == null && entriesArr == null ->
                seenValues.first()
            sections.isNotEmpty() -> sections.joinToString("\n\n")
            else -> raw
        }
        title to body
    }.getOrDefault(fallbackTitle to raw)

    private fun parseMarkdownDocument(
        raw: String,
        fallbackTitle: String,
    ): Pair<String, String> {
        val lines = raw.lines()
        val headingIdx = lines.indexOfFirst { it.trimStart().startsWith("#") }
        return if (headingIdx >= 0) {
            val title = lines[headingIdx].trimStart('#', ' ').trim().ifBlank { fallbackTitle }
            val body = (lines.take(headingIdx) + lines.drop(headingIdx + 1))
                .joinToString("\n")
                .trim()
                .ifBlank { raw }
            title to body
        } else {
            fallbackTitle to raw
        }
    }
}
