package com.videoeditor.core

import java.text.Normalizer

/** A stored library name and stable database id; duplicate names in different folders stay distinct. */
data class LibrarySearchName(val id: Long, val name: String)

/** Offline mixed-case, Unicode, partial-name and typo matching for actual library items. */
object LibraryNameSearch {
    private val extension = Regex("\\.(mp4|mov|mkv|webm|mp3|wav|m4a|aac|ogg|flac|jpg|jpeg|png|webp|gif)$", RegexOption.IGNORE_CASE)
    private fun normalized(value: String): String =
        ToolSearch.norm(Normalizer.normalize(value.trim().replace(extension, ""), Normalizer.Form.NFKC))

    // Common sound names people search for by sound rather than exact spelling.
    // Literal names in either script still match, including unrelated Bengali names.
    private val soundAliases = listOf(
        listOf("wash", "woosh", "whoosh", "wosh", "ওয়াশ", "ওয়াশ", "উশ", "হুশ"),
        listOf("fa", "ফা"),
        listOf("fart", "ফার্ট"),
    ).map { names -> names.map(::normalized).distinct() }

    private fun variants(q: String): List<String> = listOf(q) +
        soundAliases.firstOrNull { q in it }.orEmpty().filter { it != q }

    private fun score(q: String, name: String): Int {
        if (name.isBlank() || q.isBlank()) return 0
        val direct = ToolSearch.score(q, name)
        val compact = name.replace(" ", "")
        val cq = q.replace(" ", "")
        val joined = when {
            compact == cq -> 990
            compact.startsWith(cq) -> 810
            compact.contains(cq) -> 710
            else -> 0
        }
        // Match a misspelled single word in a longer filename, not just the whole filename.
        val token = if (!q.contains(" ")) name.split(" ").maxOfOrNull {
            minOf(690, ToolSearch.score(q, it))
        } ?: 0 else 0
        return maxOf(direct, joined, token)
    }

    /** Exact/prefix names come first; the database's recent-first order breaks equal scores. */
    fun rankedIds(query: String, names: List<LibrarySearchName>): List<Long> {
        val q = normalized(query).take(80)
        if (q.isBlank()) return emptyList()
        val queries = variants(q)
        return names.mapNotNull { entry ->
            val name = normalized(entry.name).take(250)
            val rank = queries.mapIndexed { index, variant ->
                val match = score(variant, name)
                if (match == 0) 0 else if (index == 0) match else maxOf(1, match - 90)
            }.maxOrNull() ?: 0
            if (rank > 0) entry.id to rank else null
        }.sortedByDescending { it.second }.map { it.first }.distinct()
    }
}
