package com.example.ai

/**
 * Extracts and repairs mildly malformed JSON objects produced by LLMs (e.g. missing final `}`,
 * trailing commas, markdown fences, `<think>...</think>` blocks, or mismatched brackets) so tool
 * calls execute reliably instead of leaking raw JSON into the user-visible chat stream.
 */
object AiJsonRepair {

    private val THINK_BLOCK_REGEX = Regex("(?is)<think>.*?</think>")
    private val FENCE_REGEX = Regex("(?is)```(?:json)?\\s*(.*?)\\s*```")
    private val TRAILING_COMMA_REGEX = Regex(",\\s*([}\\]])")

    /**
     * Returns true if [raw] appears to be a structured agent JSON payload (even if truncated or
     * missing closing braces) that should never be displayed verbatim to end users.
     */
    fun looksLikeJsonPayload(raw: String): Boolean {
        val cleaned = stripNoise(raw)
        if (cleaned.isEmpty()) return false
        if (cleaned.startsWith("{") && cleaned.contains("\"")) return true
        val lower = cleaned.lowercase()
        val hasAgentKeys = ("\"tools\"" in lower || "\"intent\"" in lower || "\"thought\"" in lower || "\"plancard\"" in lower)
        return hasAgentKeys && "{" in cleaned
    }

    /**
     * Attempts to extract the primary JSON object from [raw] and repair common structural glitches
     * (trailing commas, missing/mismatched closing delimiters, unclosed quotes).
     */
    fun extractAndRepairJsonObject(raw: String): String? {
        val cleaned = stripNoise(raw)
        val start = cleaned.indexOf('{')
        if (start < 0) return null

        val lastClose = cleaned.lastIndexOf('}')
        val slice = if (lastClose > start) {
            // Keep trailing characters too when the root object is missing its final '}' (e.g. ends with ']')
            val afterLastClose = cleaned.substring(lastClose + 1)
            val tailEndsBracket = afterLastClose.trimStart().startsWith("]")
            if (tailEndsBracket) cleaned.substring(start) else cleaned.substring(start, lastClose + 1)
        } else {
            cleaned.substring(start)
        }

        val noTrailingCommas = TRAILING_COMMA_REGEX.replace(slice, "$1")
        return balanceDelimiters(noTrailingCommas)
    }

    /**
     * Removes `<think>...</think>` blocks and unwraps markdown JSON code fences when present.
     */
    internal fun stripNoise(raw: String): String {
        val withoutThink = THINK_BLOCK_REGEX.replace(raw, "").trim()
        val fenceMatch = FENCE_REGEX.find(withoutThink)
        return (fenceMatch?.groupValues?.getOrNull(1) ?: withoutThink).trim()
    }

    private fun balanceDelimiters(input: String): String {
        val out = StringBuilder(input.length + 8)
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            if (inString) {
                // Convert raw unescaped newlines inside JSON string literals into \n
                when (ch) {
                    '\n' -> out.append("\\n")
                    '\r' -> Unit
                    '\t' -> out.append("\\t")
                    else -> out.append(ch)
                }
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
                continue
            }

            when (ch) {
                '"' -> {
                    inString = true
                    out.append(ch)
                }
                '{', '[' -> {
                    stack.addLast(ch)
                    out.append(ch)
                }
                '}', ']' -> {
                    if (stack.isEmpty()) {
                        // Drop stray closing delimiter outside root object
                        i++
                        continue
                    }
                    val expectedClose = if (stack.last() == '{') '}' else ']'
                    if (ch == expectedClose) {
                        trimTrailingComma(out)
                        stack.removeLast()
                        out.append(ch)
                    } else {
                        // Close mismatched inner containers until matching opener or skip stray char
                        val neededOpen = if (ch == '}') '{' else '['
                        if (stack.contains(neededOpen)) {
                            while (stack.isNotEmpty() && stack.last() != neededOpen) {
                                trimTrailingComma(out)
                                val top = stack.removeLast()
                                out.append(if (top == '{') '}' else ']')
                            }
                            if (stack.isNotEmpty()) {
                                trimTrailingComma(out)
                                stack.removeLast()
                                out.append(ch)
                            }
                        }
                    }
                }
                else -> out.append(ch)
            }
            i++
        }

        if (inString) {
            if (escaped && out.isNotEmpty()) out.deleteCharAt(out.length - 1)
            out.append('"')
        }

        // Remove any dangling trailing comma or colon before closing remaining open containers
        while (stack.isNotEmpty()) {
            trimTrailingComma(out)
            val top = stack.removeLast()
            out.append(if (top == '{') '}' else ']')
        }

        return TRAILING_COMMA_REGEX.replace(out.toString(), "$1")
    }

    private fun trimTrailingComma(sb: StringBuilder) {
        var idx = sb.length - 1
        while (idx >= 0 && sb[idx].isWhitespace()) idx--
        if (idx >= 0 && sb[idx] == ',') {
            sb.deleteCharAt(idx)
        }
    }
}
