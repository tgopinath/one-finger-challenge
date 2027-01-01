package com.baniantree.lang

import java.util.concurrent.ConcurrentHashMap

/** English → another language: whole text first, then text with values ("{0} days left"), then the words around numbers. */
class Dictionary(private val words: Map<String, String>) {
    private class Pattern(val lits: List<String>, val word: String, val letters: Int, val to: String) {
        val regex by lazy { Regex("^" + lits.joinToString("(.*?)") { Regex.escape(it) } + "$", RegexOption.DOT_MATCHES_ALL) }
    }

    private val lower = HashMap<String, String>().apply { words.forEach { (k, v) -> if ('{' !in k) put(k.lowercase(), v) } }
    private val patterns = words.filterKeys { HOLE.containsMatchIn(it) }.map { (k, v) ->
        val lits = k.split(HOLE)
        Pattern(lits, lits.maxBy { it.length }.trim(), lits.sumOf { l -> l.count { it in 'a'..'z' || it in 'A'..'Z' } }, v)
    }.filter { it.letters >= 2 }.sortedByDescending { it.letters }
    private val cache = ConcurrentHashMap<String, String>()

    fun translate(s: String): String {
        if (s.length > 1500 || !LETTERS.containsMatchIn(s)) return s
        cache[s]?.let { return it }
        val n = s.replace(SPACE, " ").trim()
        // Several lines: as one text when it is known, else line by line.
        val lines = if ('\n' in s && exact(n) == null) s.split('\n').joinToString("\n") { translate(it) }.takeIf { it != s } else null
        val r = if (lines == null) find(n, 2) else null
        val out = if (lines != null) lines else if (r == null) s else s.takeWhile { it.isWhitespace() } + r + s.takeLastWhile { it.isWhitespace() }
        if (cache.size > 4000) cache.clear()
        cache[s] = out
        return out
    }

    private fun exact(s: String): String? {
        words[s]?.let { return it }
        val m = EDGE.matchEntire(s)
        if (m != null && m.groupValues[2].isNotEmpty() && m.groupValues[2] != s) words[m.groupValues[2]]?.let { return m.groupValues[1] + it + m.groupValues[3] }
        // Headings the app draws in capitals.
        if (s.length > 2 && s == s.uppercase()) {
            lower[s.lowercase()]?.let { return it.uppercase() }
            m?.let { lower[it.groupValues[2].lowercase()]?.let { t -> return it.groupValues[1] + t.uppercase() + it.groupValues[3] } }
        }
        return null
    }

    private fun find(s: String, depth: Int): String? {
        exact(s)?.let { return it }
        for (p in patterns) {
            if (p.word !in s) continue
            val m = p.regex.matchEntire(s) ?: continue
            if (m.groupValues.drop(1).any { DOT.containsMatchIn(it) }) continue // pieces between dots come one by one below
            return HOLE.replace(p.to) { h ->
                val i = h.value.substring(1, h.value.length - 1).toInt()
                val v = m.groupValues.getOrNull(i + 1).orEmpty()
                when {
                    p.lits[i].lastOrNull()?.isLetter() == true && v in PLURAL -> ""
                    depth > 0 && LETTERS.containsMatchIn(v) -> find(v.trim(), depth - 1)?.let { t -> v.takeWhile { it.isWhitespace() } + t + v.takeLastWhile { it.isWhitespace() } } ?: v
                    else -> v
                }
            }
        }
        // "5 going · 3 spots left": each piece on its own; a name or a value in between stays.
        if (depth > 0 && DOT.containsMatchIn(s)) {
            var some = false
            val out = split(s, DOT).joinToString("") { part ->
                val t = if (LETTERS.containsMatchIn(part)) find(part.trim(), depth - 1) else null
                if (t == null) part else { some = true; part.takeWhile { it.isWhitespace() } + t + part.takeLastWhile { it.isWhitespace() } }
            }
            if (some) return out
        }
        var known = false
        val parts = split(s, SEPARATOR)
        if (parts.size < 2) return null
        val out = parts.map { part ->
            if (!part.any { it in 'a'..'z' || it in 'A'..'Z' }) return@map part
            val t = exact(part.trim()) ?: return null
            known = true
            part.takeWhile { it.isWhitespace() } + t + part.takeLastWhile { it.isWhitespace() }
        }
        return if (known) out.joinToString("") else null
    }

    private fun split(s: String, by: Regex): List<String> {
        val out = ArrayList<String>()
        var at = 0
        for (m in by.findAll(s)) { out += s.substring(at, m.range.first); out += m.value; at = m.range.last + 1 }
        out += s.substring(at)
        return out
    }

    private companion object {
        val HOLE = Regex("\\{\\d+\\}")
        val LETTERS = Regex("[A-Za-z]{2}")
        val SPACE = Regex("\\s+")
        val EDGE = Regex("^([^A-Za-z]*)(.*?)([^A-Za-z)]*)$", RegexOption.DOT_MATCHES_ALL)
        val DOT = Regex("\\s*[·|•]\\s*")
        val SEPARATOR = Regex("\\s*[·|•:/,]\\s*|\\s+[–—-]\\s+|\\d[\\d.,:%×x]*")
        val PLURAL = setOf("", "s", "es", "ies", "y")
    }
}
