package com.vamshi.field.domain.model.reports

import com.vamshi.field.domain.model.people.AgeBracket
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The seeded norm tables must satisfy the same contract the UI classifies against.
 *
 * This is the test whose absence let the real bug ship: every "Needs Improvement" row was
 * encoded as percentile 40, which sits exactly on the HEALTHY boundary, so every
 * below-standard result rendered Yellow no matter what the UI did. Fixing UI thresholds
 * alone would not have surfaced a single extra Red.
 *
 * Reads the CSV from the source tree rather than through Android assets so it stays a plain
 * JVM test.
 */
class SeedNormsConsistencyTest {

    private fun normsCsv(): File =
        sequenceOf(File("app/src/main/assets/norms.csv"), File("src/main/assets/norms.csv"))
            .firstOrNull { it.exists() }
            ?: error("norms.csv not found relative to ${File("").absolutePath}")

    private data class Row(
        val testId: String, val sex: String, val ageMin: Int, val ageMax: Int,
        val percentile: Int, val classification: String
    )

    private fun rows(): List<Row> {
        val lines = normsCsv().readLines().filter { it.isNotBlank() }
        val header = lines.first().removePrefix("\uFEFF").split(",").map { it.trim() }
        fun idx(name: String) = header.indexOf(name).also { require(it >= 0) { "missing column $name" } }
        return lines.drop(1).map { line ->
            val c = line.split(",")
            Row(
                testId = c[idx("testId")].trim(),
                sex = c[idx("sex")].trim(),
                ageMin = c[idx("ageMin")].trim().toFloat().toInt(),
                ageMax = c[idx("ageMax")].trim().toFloat().toInt(),
                percentile = c[idx("percentile")].trim().toInt(),
                classification = c[idx("classification")].trim()
            )
        }
    }

    private fun expected(classification: String): Classification = when {
        classification.startsWith("Needs", ignoreCase = true) -> Classification.NEEDS_IMPROVEMENT
        classification.startsWith("Healthy", ignoreCase = true) -> Classification.HEALTHY
        classification.startsWith("Superior", ignoreCase = true) -> Classification.SUPERIOR
        else -> error("unrecognised classification: $classification")
    }

    @Test
    fun `every norm row's percentile classifies to its own classification`() {
        val offenders = rows().filter {
            PerformanceThresholds.classify(it.percentile) != expected(it.classification)
        }
        assertTrue(
            "${offenders.size} norm rows classify against their own label. " +
                "First few: " + offenders.take(5).joinToString { "${it.testId}/${it.sex}/${it.classification}=p${it.percentile}" },
            offenders.isEmpty()
        )
    }

    /**
     * Overlapping age ranges are a real defect, not a tidiness issue: the norm lookup is
     * `:age BETWEEN ageMin AND ageMax`, so a 25-year-old matching both a 20-29 row and a
     * 20-40 row gets whichever the query happens to return first. Wall-sit and
     * shoulder-flexibility carried both schemes at once.
     */
    @Test
    fun `no test has overlapping age ranges for a given sex`() {
        val offenders = mutableListOf<String>()
        rows().groupBy { it.testId to it.sex }.forEach { (key, group) ->
            val ranges = group.map { it.ageMin to it.ageMax }.distinct().sortedBy { it.first }
            ranges.zipWithNext { a, b ->
                if (a.second >= b.first) offenders += "${key.first}/${key.second}: $a overlaps $b"
            }
        }
        assertTrue("overlapping norm age ranges:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /**
     * Each test × sex × age range needs exactly one row per classification. A row filed under the
     * wrong sex breaks two groups at once: Push-Up women 40–49 were left with only a Superior band,
     * and out-of-range scores clamp to the nearest band, so every score (0 included) read Superior.
     *
     * [KNOWN_DUPLICATE_BAND_SETS] carry two overlapping norm sets under one variant. The lookup
     * keeps the highest percentile, so they grade generously. Which set to keep is a data decision;
     * remove an id from the list once its CSV rows are cleaned up.
     */
    @Test
    fun `every age range has exactly one band per classification`() {
        val want = listOf(Classification.NEEDS_IMPROVEMENT, Classification.HEALTHY, Classification.SUPERIOR).sorted()
        val offenders = rows()
            .filter { it.testId !in KNOWN_DUPLICATE_BAND_SETS }
            .groupBy { Triple(it.testId, it.sex, it.ageMin to it.ageMax) }
            .filter { (_, group) -> group.map { expected(it.classification) }.sorted() != want }
            .map { (key, group) -> "${key.first}/${key.second}/${key.third}: ${group.map { it.classification }}" }
        assertTrue("age ranges without exactly one band per class:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /**
     * The bands must run in the direction `tests.csv` declares. `isHigherBetter` decides which
     * band an out-of-range score clamps to, and which trial counts as best: Ruler Drop and
     * Butterfly Stretch had lower-is-better bands under a higher-is-better flag, so a 0.5 cm catch
     * (the best possible) graded red. BESS once graded 21–30 errors as Superior.
     */
    @Test
    fun `band direction matches the test's isHigherBetter flag`() {
        val higherBetter = testsHigherBetter()
        val offenders = mutableListOf<String>()
        bandFloors().forEach { (key, floors) ->
            val (testId, sex, ages) = key
            val hib = higherBetter[testId] ?: return@forEach
            val (ni, healthy, superior) = floors
            val ok = if (hib) ni < healthy && healthy < superior else ni > healthy && healthy > superior
            if (!ok) offenders += "$testId/$sex/$ages higherBetter=$hib floors NI=$ni H=$healthy S=$superior"
        }
        assertTrue("bands run against isHigherBetter:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    /** Lowest score of each band, NI/Healthy/Superior, for groups that have exactly one of each. */
    private fun bandFloors(): Map<Triple<String, String, Pair<Int, Int>>, Triple<Double, Double, Double>> {
        val lines = normsCsv().readLines().filter { it.isNotBlank() }
        val header = lines.first().removePrefix("\uFEFF").split(",").map { it.trim() }
        fun idx(name: String) = header.indexOf(name)
        return lines.drop(1).map { it.split(",") }
            .groupBy { c ->
                Triple(c[idx("testId")].trim(), c[idx("sex")].trim(),
                    c[idx("ageMin")].trim().toFloat().toInt() to c[idx("ageMax")].trim().toFloat().toInt())
            }
            .mapNotNull { (key, group) ->
                val floor = group.associate { c ->
                    expected(c[idx("classification")].trim()) to
                        minOf(c[idx("minScore")].trim().toDouble(), c[idx("maxScore")].trim().toDouble())
                }
                if (group.size != 3 || floor.size != 3) return@mapNotNull null
                key to Triple(
                    floor.getValue(Classification.NEEDS_IMPROVEMENT),
                    floor.getValue(Classification.HEALTHY),
                    floor.getValue(Classification.SUPERIOR)
                )
            }.toMap()
    }

    private fun testsHigherBetter(): Map<String, Boolean> {
        val file = sequenceOf(File("app/src/main/assets/tests.csv"), File("src/main/assets/tests.csv"))
            .firstOrNull { it.exists() } ?: error("tests.csv not found")
        val lines = file.readLines().filter { it.isNotBlank() }
        val header = lines.first().removePrefix("\uFEFF").split(",").map { it.trim() }
        val id = header.indexOf("id")
        val hib = header.indexOf("isHigherBetter")
        // Descriptions contain no commas before isHigherBetter (column 5), so a plain split holds.
        return lines.drop(1).map { it.split(",") }.associate { it[id].trim() to it[hib].trim().equals("TRUE", true) }
    }

    private companion object {
        val KNOWN_DUPLICATE_BAND_SETS = setOf("test_shuttle_run", "test_toe_touch")
    }

    /**
     * Age ranges still outside [AgeBracket] belong to 7 adult-only tests whose source
     * standards grade by decade (push-up, curl-up, Cooper, BESS, ...). Collapsing those into
     * the app's brackets would discard validated age-grading, so it is a data decision rather
     * than a code change. This test documents the remaining set instead of asserting on it;
     * turn it into an assertion once those tests are rebracketed.
     */
    @Test
    fun `report age ranges not yet aligned to AgeBracket`() {
        val stray = rows()
            .filter { row -> AgeBracket.entries.none { row.ageMin == it.minAge && row.ageMax == it.maxAge } }
            .map { it.testId }
            .distinct()
            .sorted()
        println("Tests still on source decade bands (${stray.size}): $stray")
    }
}
