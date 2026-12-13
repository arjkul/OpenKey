package com.example.ime

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class SwipePoint(val x: Float, val y: Float)

data class SwipeKeyRect(
    val char: Char,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom
}

/**
 * Pure Kotlin, 100% on-device SHARK2-inspired gesture-typing decoder.
 * Combines resampled 2D location distance, normalized shape distance, start/end key proximity,
 * key-sequence coverage, and word frequency ranking.
 */
object SwipeTypingDecoder {

    private const val RESAMPLE_COUNT = 28

    // Fallback standard QWERTY geometry (used for unit tests or before layout bounds arrive)
    val defaultQwertyCenters: Map<Char, SwipePoint> by lazy {
        val map = LinkedHashMap<Char, SwipePoint>(26)
        "qwertyuiop".forEachIndexed { i, c -> map[c] = SwipePoint(i + 0.5f, 0.5f) }
        "asdfghjkl".forEachIndexed { i, c -> map[c] = SwipePoint(i + 1.0f, 1.5f) }
        "zxcvbnm".forEachIndexed { i, c -> map[c] = SwipePoint(i + 2.0f, 2.5f) }
        map
    }

    /**
     * Decodes a user swipe path into up to [maxCandidates] ranked English/custom words.
     */
    fun decode(
        rawPoints: List<SwipePoint>,
        keyRects: List<SwipeKeyRect> = emptyList(),
        extraWords: Collection<String> = emptyList(),
        maxCandidates: Int = 3
    ): List<String> {
        if (rawPoints.size < 2) return emptyList()

        val keyCenters: Map<Char, SwipePoint>
        val keyPitch: Float
        if (keyRects.size >= 26) {
            keyCenters = keyRects.associate { it.char.lowercaseChar() to SwipePoint(it.centerX, it.centerY) }
            keyPitch = keyRects.map { it.width }.average().toFloat().coerceAtLeast(1f)
        } else {
            keyCenters = defaultQwertyCenters
            keyPitch = 1.0f
        }

        val startPoint = rawPoints.first()
        val endPoint = rawPoints.last()
        val pathLength = computePathLength(rawPoints)
        if (pathLength < keyPitch * 0.45f) return emptyList()

        // Normalize everything into key-width units so thresholds are screen-size independent
        val normalizedCenters = keyCenters.mapValues { (_, pt) ->
            SwipePoint(pt.x / keyPitch, pt.y / keyPitch)
        }
        val normalizedTrace = rawPoints.map { SwipePoint(it.x / keyPitch, it.y / keyPitch) }
        val normalizedStart = SwipePoint(startPoint.x / keyPitch, startPoint.y / keyPitch)
        val normalizedEnd = SwipePoint(endPoint.x / keyPitch, endPoint.y / keyPitch)
        val normalizedPathLen = pathLength / keyPitch

        val startCandidates = nearestKeys(normalizedStart, normalizedCenters, maxDist = 1.35f)
        val endCandidates = nearestKeys(normalizedEnd, normalizedCenters, maxDist = 1.35f)
        if (startCandidates.isEmpty() || endCandidates.isEmpty()) return emptyList()

        val startDistMap = startCandidates.toMap()
        val endDistMap = endCandidates.toMap()

        val resampledUser = resamplePolyline(normalizedTrace, RESAMPLE_COUNT)
        val normalizedUserShape = normalizeShape(resampledUser)

        // Extract ordered sequence of keys the finger passed close to, for fast subsequence bonus
        val visitedKeys = extractVisitedKeys(normalizedTrace, normalizedCenters)

        // Merge built-in frequency lexicon + user personal dictionary words
        val candidatePool = buildList {
            if (extraWords.isNotEmpty()) {
                extraWords.forEach { raw ->
                    val cleaned = raw.trim().lowercase()
                    if (cleaned.length >= 2 && cleaned.all { it in 'a'..'z' }) {
                        // Give user's personal dictionary words a strong frequency rank (top 150)
                        add(cleaned to 120)
                    }
                }
            }
            addAll(SwipeLexicon.wordsWithRank)
        }

        val totalVocab = SwipeLexicon.wordsWithRank.size.coerceAtLeast(1).toFloat()
        val scored = ArrayList<Pair<String, Float>>(64)
        val seenWords = HashSet<String>(candidatePool.size)

        for ((word, rank) in candidatePool) {
            if (!seenWords.add(word)) continue
            val firstChar = word.first()
            val lastChar = word.last()

            val startErr = startDistMap[firstChar] ?: continue
            val endErr = endDistMap[lastChar] ?: continue

            val idealRaw = buildWordPolyline(word, normalizedCenters) ?: continue
            val idealLen = computePathLength(idealRaw)

            // Reject extreme length mismatches early for speed & precision
            if (idealLen > 0.2f) {
                val lenRatio = normalizedPathLen / idealLen
                if (lenRatio < 0.42f || lenRatio > 2.65f) continue
            } else if (normalizedPathLen > 2.2f) {
                continue
            }

            val resampledIdeal = resamplePolyline(idealRaw, RESAMPLE_COUNT)
            val locationDist = meanPointDistance(resampledUser, resampledIdeal)

            val normalizedIdealShape = normalizeShape(resampledIdeal)
            val shapeDist = meanPointDistance(normalizedUserShape, normalizedIdealShape)

            // Length discrepancy penalty
            val lengthPenalty = abs(normalizedPathLen - idealLen) * 0.16f

            // Subsequence coverage check: how well the word's compressed letters appear in order
            val compressed = compressDuplicates(word)
            val matchedRatio = subsequenceCoverage(compressed, visitedKeys)
            val coveragePenalty = (1f - matchedRatio) * 1.15f

            // Frequency prior (small enough not to override a clearly closer geometric match,
            // strong enough to break ties like "the" vs "tee" or "hello" vs "helo")
            val freqPenalty = (rank.coerceAtLeast(0).toFloat() / totalVocab) * 0.42f

            // Combined SHARK2-style score (lower is better)
            val totalScore = (locationDist * 1.00f) +
                (shapeDist * 0.85f) +
                (startErr * 0.95f) +
                (endErr * 0.95f) +
                lengthPenalty +
                coveragePenalty +
                freqPenalty

            scored.add(word to totalScore)
        }

        scored.sortBy { it.second }

        val best = scored
            .take(maxCandidates)
            .filter { it.second < 4.5f }
            .map { it.first }

        return best
    }

    fun applyShiftCasing(word: String, shiftMode: ShiftMode): String {
        if (word.isEmpty()) return word
        return when (shiftMode) {
            ShiftMode.OFF -> word.lowercase()
            ShiftMode.SINGLE -> word.replaceFirstChar { it.uppercaseChar() }
            ShiftMode.CAPS_LOCK -> word.uppercase()
        }
    }

    private fun nearestKeys(
        pt: SwipePoint,
        centers: Map<Char, SwipePoint>,
        maxDist: Float
    ): List<Pair<Char, Float>> {
        val result = ArrayList<Pair<Char, Float>>(6)
        for ((ch, center) in centers) {
            val d = hypot(pt.x - center.x, pt.y - center.y)
            if (d <= maxDist) {
                result.add(ch to d)
            }
        }
        result.sortBy { it.second }
        return result
    }

    private fun buildWordPolyline(
        word: String,
        centers: Map<Char, SwipePoint>
    ): List<SwipePoint>? {
        val pts = ArrayList<SwipePoint>(word.length)
        var prevChar = '\u0000'
        for (c in word) {
            if (c == prevChar) continue
            val center = centers[c] ?: return null
            pts.add(center)
            prevChar = c
        }
        if (pts.size == 1) {
            // Double-letter word like "ee" or "oo"
            pts.add(pts.first())
        }
        return pts
    }

    private fun extractVisitedKeys(
        trace: List<SwipePoint>,
        centers: Map<Char, SwipePoint>
    ): String {
        val sb = StringBuilder(trace.size)
        var lastChar = '\u0000'
        for (pt in trace) {
            var bestChar = '\u0000'
            var bestDist = Float.MAX_VALUE
            for ((ch, c) in centers) {
                val d = hypot(pt.x - c.x, pt.y - c.y)
                if (d < bestDist) {
                    bestDist = d
                    bestChar = ch
                }
            }
            if (bestChar != '\u0000' && bestDist <= 1.15f && bestChar != lastChar) {
                sb.append(bestChar)
                lastChar = bestChar
            }
        }
        return sb.toString()
    }

    private fun compressDuplicates(word: String): String {
        val sb = StringBuilder(word.length)
        var prev = '\u0000'
        for (c in word) {
            if (c != prev) {
                sb.append(c)
                prev = c
            }
        }
        return sb.toString()
    }

    private fun subsequenceCoverage(target: String, visited: String): Float {
        if (target.isEmpty()) return 1f
        if (visited.isEmpty()) return 0f
        var ti = 0
        var vi = 0
        var matched = 0
        while (ti < target.length && vi < visited.length) {
            if (target[ti] == visited[vi]) {
                matched++
                ti++
                vi++
            } else {
                vi++
            }
        }
        return matched.toFloat() / target.length.toFloat()
    }

    private fun computePathLength(points: List<SwipePoint>): Float {
        var total = 0f
        for (i in 1 until points.size) {
            total += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        return total
    }

    private fun resamplePolyline(points: List<SwipePoint>, count: Int): List<SwipePoint> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return List(count) { points.first() }

        val totalLen = computePathLength(points)
        if (totalLen <= 1e-4f) return List(count) { points.first() }

        val step = totalLen / (count - 1)
        val out = ArrayList<SwipePoint>(count)
        out.add(points.first())

        var accumulated = 0f
        var prev = points.first()
        var idx = 1
        while (idx < points.size && out.size < count) {
            val curr = points[idx]
            val segLen = hypot(curr.x - prev.x, curr.y - prev.y)
            if (accumulated + segLen >= step && segLen > 1e-5f) {
                val t = (step - accumulated) / segLen
                val nx = prev.x + t * (curr.x - prev.x)
                val ny = prev.y + t * (curr.y - prev.y)
                val newPt = SwipePoint(nx, ny)
                out.add(newPt)
                prev = newPt
                accumulated = 0f
            } else {
                accumulated += segLen
                prev = curr
                idx++
            }
        }
        while (out.size < count) {
            out.add(points.last())
        }
        return out
    }

    private fun normalizeShape(points: List<SwipePoint>): List<SwipePoint> {
        if (points.isEmpty()) return emptyList()
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var sumX = 0f
        var sumY = 0f

        for (p in points) {
            minX = min(minX, p.x)
            maxX = max(maxX, p.x)
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
            sumX += p.x
            sumY += p.y
        }

        val cx = sumX / points.size
        val cy = sumY / points.size
        val scale = max(maxX - minX, maxY - minY).coerceAtLeast(0.75f)
        return points.map { p ->
            SwipePoint((p.x - cx) / scale, (p.y - cy) / scale)
        }
    }

    private fun meanPointDistance(a: List<SwipePoint>, b: List<SwipePoint>): Float {
        val n = min(a.size, b.size)
        if (n == 0) return Float.MAX_VALUE
        var sum = 0f
        for (i in 0 until n) {
            sum += hypot(a[i].x - b[i].x, a[i].y - b[i].y)
        }
        return sum / n
    }
}
