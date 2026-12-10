package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.ml.GenreClassifier
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ClassificationBenchmarkTest {

    data class EvalRow(
        val id: Int,
        val lang: String,
        val kind: String,
        val caption: String,
        val hashtags: List<String>,
        val audio: String,
        val creator: String,
        val creatorHistory: Map<GenreCategory, Int>,
        val expected: GenreCategory,
        val acceptable: Set<GenreCategory>
    )

    data class EvalSummary(
        val label: String,
        val total: Int,
        val exactAcc: Double,
        val acc: Double,
        val macroP: Double,
        val macroR: Double,
        val macroF1: Double,
        val unknownSpecificity: Double,
        val unknownFalsePositives: Int,
        val coverage: Double,
        val elapsedMs: Double
    )

    private fun loadDataset(): List<EvalRow> {
        val stream = javaClass.classLoader!!.getResourceAsStream("classification_eval_dataset.json")
            ?: error("classification_eval_dataset.json missing")
        val raw = stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        val arr = JSONArray(raw)
        val list = ArrayList<EvalRow>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val tagsArr = obj.getJSONArray("hashtags")
            val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
            val accArr = obj.getJSONArray("acceptable")
            val acceptable = (0 until accArr.length()).mapNotNull { runCatching { GenreCategory.valueOf(accArr.getString(it)) }.getOrNull() }.toSet()
            val histObj = obj.getJSONObject("creatorHistory")
            val hist = mutableMapOf<GenreCategory, Int>()
            histObj.keys().forEach { k ->
                runCatching { GenreCategory.valueOf(k) }.getOrNull()?.let { cat ->
                    hist[cat] = histObj.getInt(k)
                }
            }
            val exp = runCatching { GenreCategory.valueOf(obj.getString("expected")) }.getOrDefault(GenreCategory.UNKNOWN)
            list.add(
                EvalRow(
                    id = obj.getInt("id"),
                    lang = obj.getString("lang"),
                    kind = obj.getString("kind"),
                    caption = obj.getString("caption"),
                    hashtags = tags,
                    audio = obj.optString("audio", ""),
                    creator = obj.optString("creator", ""),
                    creatorHistory = hist,
                    expected = exp,
                    acceptable = if (acceptable.isEmpty()) setOf(exp) else acceptable
                )
            )
        }
        return list
    }

    private fun runEval(
        label: String,
        dataset: List<EvalRow>,
        printPerCategory: Boolean = false,
        predictor: (EvalRow, ReelMetadataSnapshot) -> Pair<GenreCategory, Float>
    ): EvalSummary {
        val tp = mutableMapOf<GenreCategory, Int>().withDefault { 0 }
        val fp = mutableMapOf<GenreCategory, Int>().withDefault { 0 }
        val fn = mutableMapOf<GenreCategory, Int>().withDefault { 0 }

        var exactHits = 0
        var acceptableHits = 0
        var unknownTotal = 0
        var unknownCorrect = 0
        var unknownFP = 0
        var covered = 0

        var highConfTotal = 0
        var highConfHits = 0
        var lowConfTotal = 0
        var lowConfHits = 0

        val t0 = System.nanoTime()
        for (row in dataset) {
            val meta = ReelMetadataSnapshot(
                creatorUsername = row.creator.ifBlank { null },
                caption = row.caption.ifBlank { null },
                hashtags = row.hashtags,
                rawHashtags = row.hashtags,
                audioTitle = row.audio.ifBlank { null }
            )
            val (top, conf) = predictor(row, meta)
            if (top != GenreCategory.UNKNOWN) {
                covered++
                if (conf >= 0.70f) {
                    highConfTotal++
                    if (top in row.acceptable) highConfHits++
                } else {
                    lowConfTotal++
                    if (top in row.acceptable) lowConfHits++
                }
            }
            if (top == row.expected) exactHits++
            if (top in row.acceptable) acceptableHits++

            if (row.expected == GenreCategory.UNKNOWN) {
                unknownTotal++
                if (top == GenreCategory.UNKNOWN) unknownCorrect++
                else {
                    unknownFP++
                    if (printPerCategory) println("UNKNOWN_FP id=${row.id} pred=$top(${"%.2f".format(conf)}) cap='${row.caption}' tags=${row.hashtags}")
                }
            }

            if (top in row.acceptable) {
                tp[top] = tp.getValue(top) + 1
            } else {
                fp[top] = fp.getValue(top) + 1
                fn[row.expected] = fn.getValue(row.expected) + 1
                if (printPerCategory && row.expected != GenreCategory.UNKNOWN) {
                    println("MISS id=${row.id} exp=${row.expected} got=$top(${"%.2f".format(conf)}) cap='${row.caption}' tags=${row.hashtags}")
                }
            }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0

        val precList = mutableListOf<Double>()
        val recList = mutableListOf<Double>()
        val f1List = mutableListOf<Double>()
        for (c in GenreCategory.entries) {
            val cTp = tp.getValue(c).toDouble()
            val cFp = fp.getValue(c).toDouble()
            val cFn = fn.getValue(c).toDouble()
            if (cTp + cFp + cFn == 0.0) continue
            val p = if (cTp + cFp > 0) cTp / (cTp + cFp) else 0.0
            val r = if (cTp + cFn > 0) cTp / (cTp + cFn) else 0.0
            val f1 = if (p + r > 0) 2.0 * p * r / (p + r) else 0.0
            precList.add(p)
            recList.add(r)
            f1List.add(f1)
            if (printPerCategory) {
                println("CAT[${label}] ${c.name}: TP=${cTp.toInt()} FP=${cFp.toInt()} FN=${cFn.toInt()} P=${"%.3f".format(p)} R=${"%.3f".format(r)} F1=${"%.3f".format(f1)}")
            }
        }

        val summary = EvalSummary(
            label = label,
            total = dataset.size,
            exactAcc = exactHits.toDouble() / dataset.size,
            acc = acceptableHits.toDouble() / dataset.size,
            macroP = precList.average(),
            macroR = recList.average(),
            macroF1 = f1List.average(),
            unknownSpecificity = if (unknownTotal > 0) unknownCorrect.toDouble() / unknownTotal else 1.0,
            unknownFalsePositives = unknownFP,
            coverage = covered.toDouble() / dataset.size,
            elapsedMs = elapsedMs
        )
        println(
            "SUMMARY[$label]: total=${summary.total} exactAcc=${"%.4f".format(summary.exactAcc)} acc=${"%.4f".format(summary.acc)} " +
                "macroP=${"%.4f".format(summary.macroP)} macroR=${"%.4f".format(summary.macroR)} macroF1=${"%.4f".format(summary.macroF1)} " +
                "unkSpec=${"%.4f".format(summary.unknownSpecificity)} unkFP=${summary.unknownFalsePositives} " +
                "coverage=${"%.4f".format(summary.coverage)} totalMs=${"%.2f".format(summary.elapsedMs)} perReelMs=${"%.4f".format(summary.elapsedMs / summary.total)} " +
                "calHighAcc=${if (highConfTotal > 0) "%.3f".format(highConfHits.toDouble() / highConfTotal) else "N/A"}($highConfTotal) " +
                "calLowAcc=${if (lowConfTotal > 0) "%.3f".format(lowConfHits.toDouble() / lowConfTotal) else "N/A"}($lowConfTotal)"
        )
        return summary
    }

    @Test
    fun benchmark_hybrid_layers_and_mandatory_examples() {
        val dataset = loadDataset()
        assertThat(dataset.size).isAtLeast(500)

        // Warm JIT/lazy regexes once before timing
        GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "warmup #fitness"))

        val kwOnly = runEval("LAYER_AB_KEYWORD", dataset) { _, meta ->
            val p = GenreClassifier.classifyKeywordLayerOnly(meta)
            p.category to p.confidence
        }
        val semOnly = runEval("LAYER_C_SEMANTIC", dataset) { _, meta ->
            val p = GenreClassifier.classifySemanticLayerOnly(meta)
            p.category to p.confidence
        }
        val hybrid = runEval("HYBRID_V2_FULL", dataset, printPerCategory = true) { row, meta ->
            val res = GenreClassifier.classifyDetailed(meta, row.creatorHistory)
            res.primaryCategory to res.confidence
        }

        // Assert significant improvement over V1 baseline (0.6761 acc, 0.7516 macroF1, 20 unkFP)
        assertThat(hybrid.acc).isAtLeast(0.88)
        assertThat(hybrid.macroF1).isAtLeast(0.86)
        assertThat(hybrid.unknownFalsePositives).isAtMost(3)
        assertThat(hybrid.acc).isGreaterThan(kwOnly.acc)
        assertThat(hybrid.acc).isGreaterThan(semOnly.acc)

        // Assert all Section 5 mandatory examples pass cleanly
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "Best exercises for bigger biceps", hashtags = listOf("#gym", "#workout"))).primaryCategory)
            .isEqualTo(GenreCategory.FITNESS)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "Office outfits for the entire week", hashtags = listOf("#ootd", "#fashion"))).primaryCategory)
            .isEqualTo(GenreCategory.FASHION)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "When your friend says he's five minutes away", hashtags = listOf("#memes", "#relatable"))).primaryCategory)
            .isAnyOf(GenreCategory.COMEDY, GenreCategory.MEMES)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "React hooks explained in 30 seconds", hashtags = listOf("#coding", "#reactjs"))).primaryCategory)
            .isAnyOf(GenreCategory.PROGRAMMING, GenreCategory.TECHNOLOGY)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "Aaj gym mein chest workout kiya")).primaryCategory)
            .isEqualTo(GenreCategory.FITNESS)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "Bhai ye toh mere saath bhi hua hai")).primaryCategory)
            .isEqualTo(GenreCategory.UNKNOWN)
        assertThat(GenreClassifier.classifyDetailed(ReelMetadataSnapshot(caption = "Wait for the end", hashtags = listOf("#viral", "#trending"))).primaryCategory)
            .isEqualTo(GenreCategory.UNKNOWN)
    }
}
