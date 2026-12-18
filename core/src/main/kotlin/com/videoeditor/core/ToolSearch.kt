package com.videoeditor.core

import java.util.Locale

/** The stable ids are dispatched by the editor. Search works offline, including common synonyms. */
enum class EditorTool(val label: String, vararg val aliases: String) {
    REMOVE_BG("Remove BG", "remove background", "background removal", "cutout", "remove bg", "রিমুভ বিজি", "ব্যাকগ্রাউন্ড রিমুভ"),
    VIDEO_FX("Video FX", "video effect", "video effects", "b roll", "broll", "ভিডিও এফেক্ট"),
    SOUND_FX("Sound FX", "sound effect", "sound effects", "sfx", "audio effect", "সাউন্ড এফেক্ট"),
    BG_MUSIC("BG Music", "background music", "background audio", "background", "music", "bgm", "ব্যাকগ্রাউন্ড মিউজিক"),
    ADD_VIDEO("Add video", "insert video", "main video", "add clip"),
    RECENT("Recent", "recent effects", "recent media"),
    OVERLAY_FOLDER("Overlay Folder", "saved overlays", "overlay library"),
    IMAGE_SEARCH("Image Search", "search images", "image download", "photo search"),
    ADD_OVERLAY("Add overlay", "overlay", "picture in picture", "pip"),
    CAPTIONS("Captions", "auto captions", "subtitles", "subtitle"),
    TEXT("Text", "add text", "title"),
    VOICE("Voice", "voiceover", "record voice", "microphone"),
    ISOLATE_VOICE("Isolate voice", "remove noise", "voice isolation", "noise reduction"),
    EXTRACT_AUDIO("Extract Audio", "detach audio", "extract sound", "separate audio"),
    MUTE("Mute", "sound off", "mute video"),
    UNMUTE("Unmute", "sound on", "restore sound"),
    KEYFRAME("Keyframe", "key frame", "animation", "motion"),
    SPLIT("Split", "cut clip", "trim cut"),
    SPLIT_SCENES("Split Scenes", "scene detection", "scene cut"),
    TRANSITION("Transition", "video transition", "cut transition"),
    VOICE_ENHANCE("Voice enhance", "audio enhance", "volume", "fade"),
    GREEN_SCREEN("Green screen", "chroma key", "key color"),
    AUTO_CUT("AutoCut", "auto cut", "remove pauses", "silence removal"),
    CROP("Crop", "crop video", "crop image"),
    MIRROR("Mirror", "flip", "horizontal flip"),
    COMPOUND("Compound", "group clips", "combine clips"),
    UNCOMPOUND("Uncompound", "ungroup clips"),
    COPY("Copy", "copy clip"),
    PASTE("Paste", "paste clip"),
    DUPLICATE("Duplicate", "duplicate clip"),
    DELETE("Delete", "delete clip", "remove clip"),
    AUTO_DUCK("Auto Ducking", "duck audio", "duck main"),
    TEXT_STYLE("Style", "text style", "font", "typography"),
    EDIT_TEXT("Edit text", "change text", "edit words"),
    WIDTH_HEIGHT("W×H", "width height", "resize", "stretch"),
    RESTORE_BG("Restore BG", "restore background", "bring back background")
}

object ToolSearch {
    internal fun norm(s: String) = s.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
    private fun compact(s: String) = s.replace(" ", "")

    /** Optimal-string-alignment edit distance supports a swapped pair of letters. */
    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if(i==0) j else if(j==0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i-1][j]+1, d[i][j-1]+1, d[i-1][j-1]+if(a[i-1]==b[j-1]) 0 else 1)
            if(i>1 && j>1 && a[i-1]==b[j-2] && a[i-2]==b[j-1])
                d[i][j] = minOf(d[i][j], d[i-2][j-2]+1)
        }
        return d[a.length][b.length]
    }

    internal fun score(q: String, name: String): Int {
        val n = norm(name)
        if (q == n || compact(q) == compact(n)) return 1000
        if (n.startsWith(q)) return 850 - (n.length-q.length).coerceAtMost(100)
        if (n.contains(q)) return 750 - (n.length-q.length).coerceAtMost(100)
        val queryWords = q.split(" ")
        val words = n.split(" ")
        if (queryWords.all { x -> words.any { it.startsWith(x) } }) return 650
        val a = compact(q); val b = compact(n)
        if (a.length < 3) return 0
        val max = when { a.length <= 4 -> 1; a.length <= 8 -> 2; else -> 3 }
        if (kotlin.math.abs(a.length-b.length) <= max) {
            val edits = distance(a,b)
            if(edits <= max) return 550 - edits*45 - kotlin.math.abs(a.length-b.length)*4
        }
        // Typo in individual words, including a correctly typed prefix of another word.
        if(queryWords.size>1 && queryWords.all { x ->
            words.any { y -> y.startsWith(x) || (x.length>=3 && distance(x,y) <= (if(x.length>=6) 2 else 1)) }
        }) return 320
        return 0
    }

    fun suggestions(query: String): List<EditorTool> {
        val q = norm(query).take(80)
        if(q.isEmpty()) return EditorTool.entries.toList()
        return EditorTool.entries.map { tool ->
            tool to maxOf(score(q,tool.label), tool.aliases.maxOfOrNull { score(q,it) } ?: 0)
        }.filter { it.second>0 }.sortedByDescending { it.second }.map { it.first }
    }
}
