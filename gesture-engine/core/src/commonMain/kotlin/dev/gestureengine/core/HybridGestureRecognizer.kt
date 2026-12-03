package dev.gestureengine.core

/**
 * Explains which stage of [HybridGestureRecognizer] produced a match.
 */
enum class RecognitionChannel {
    DirectionChain,
    Protractor,
}

/**
 * Reason why a stroke was rejected instead of triggering a command.
 */
enum class RejectionReason {
    EmptyLibrary,
    TooFewPoints,
    PathTooShort,
    BelowThreshold,
}

/**
 * Result of classifying a single [GestureStroke].
 */
sealed interface GestureRecognitionResult {
    data class Matched(
        val templateId: String,
        val displayName: String,
        val symbol: String,
        val score: Float,
        val channel: RecognitionChannel,
        val directionChain: List<StrokeDirection>,
        val runnerUpScore: Float = 0f,
    ) : GestureRecognitionResult

    data class NoMatch(
        val reason: RejectionReason,
        val bestScore: Float = 0f,
        val bestCandidateId: String? = null,
        val directionChain: List<StrokeDirection> = emptyList(),
    ) : GestureRecognitionResult
}

/**
 * Configuration for [HybridGestureRecognizer].
 */
data class GestureRecognizerConfig(
    /** Minimum normalized similarity score in `[0, 1]` required to accept a Protractor match. */
    val minScoreThreshold: Float = 0.78f,
    /** Minimum raw stroke path length (px) to avoid accidental clicks/micro-jitters. */
    val minPathLength: Float = 48f,
    /** Minimum sampled points required to classify a stroke. */
    val minPoints: Int = 5,
    /** Resampled point count for Protractor vectorization. */
    val sampleCount: Int = ProtractorMath.DEFAULT_SAMPLE_COUNT,
    /** Maximum closureRatio (`startToEnd / pathLength`) considered a closed loop. */
    val closedLoopMaxRatio: Float = 0.32f,
    /** Minimum closureRatio considered an open stroke (when template specifies OpenOnly). */
    val openStrokeMinRatio: Float = 0.20f,
    /** Bonus added when a template's declared directionChain exactly matches the extracted chain. */
    val directionChainBoost: Float = 0.06f,
)

/**
 * Two-stage, zero-dependency, pure-Kotlin unistroke recognizer:
 * 1. Extracts an 8-direction chain for crisp angular/straight disambiguation and live HUD preview.
 * 2. Evaluates all templates using orientation-sensitive (or invariant) Protractor cosine similarity
 *    with closure guardrails and rejection thresholding.
 */
class HybridGestureRecognizer(
    templates: List<GestureTemplate> = BuiltInGestureTemplates.all,
    private val config: GestureRecognizerConfig = GestureRecognizerConfig(),
) {
    private data class PreparedTemplate(
        val template: GestureTemplate,
        val vector: FloatArray,
    )

    private var prepared: List<PreparedTemplate> = prepare(templates)

    fun templates(): List<GestureTemplate> = prepared.map { it.template }

    fun updateTemplates(templates: List<GestureTemplate>) {
        prepared = prepare(templates)
    }

    /**
     * Fast live preview check intended to be called while the user is still dragging.
     * Uses direction chain matching first, falling back to Protractor if the stroke is long enough.
     */
    fun preview(stroke: GestureStroke): GestureRecognitionResult {
        if (prepared.isEmpty()) return GestureRecognitionResult.NoMatch(RejectionReason.EmptyLibrary)
        if (stroke.size < config.minPoints || stroke.pathLength() < config.minPathLength) {
            return GestureRecognitionResult.NoMatch(RejectionReason.PathTooShort)
        }
        val chain = DirectionChainExtractor.extract(stroke)
        if (chain.isNotEmpty()) {
            val exactChainTemplate = prepared.firstOrNull {
                it.template.directionChain.isNotEmpty() && it.template.directionChain == chain
            }?.template
            if (exactChainTemplate != null && satisfiesClosure(stroke, exactChainTemplate.closureRequirement)) {
                return GestureRecognitionResult.Matched(
                    templateId = exactChainTemplate.id,
                    displayName = exactChainTemplate.displayName,
                    symbol = exactChainTemplate.symbol,
                    score = 0.92f,
                    channel = RecognitionChannel.DirectionChain,
                    directionChain = chain,
                )
            }
        }
        return recognize(stroke)
    }

    /**
     * Full classification executed when the user completes a stroke.
     */
    fun recognize(stroke: GestureStroke): GestureRecognitionResult {
        if (prepared.isEmpty()) return GestureRecognitionResult.NoMatch(RejectionReason.EmptyLibrary)
        if (stroke.size < config.minPoints) {
            return GestureRecognitionResult.NoMatch(RejectionReason.TooFewPoints)
        }
        if (stroke.pathLength() < config.minPathLength) {
            return GestureRecognitionResult.NoMatch(RejectionReason.PathTooShort)
        }

        val chain = DirectionChainExtractor.extract(stroke)
        val candidateVector = ProtractorMath.vectorize(stroke, config.sampleCount)

        var bestTemplate: GestureTemplate? = null
        var bestScore = 0f
        var bestChannel = RecognitionChannel.Protractor
        var runnerUpScore = 0f

        // Aggregate best score per distinct gesture ID (multiple samples per ID allowed).
        val bestById = LinkedHashMap<String, Triple<GestureTemplate, Float, RecognitionChannel>>()

        for (entry in prepared) {
            val tpl = entry.template
            if (!satisfiesClosure(stroke, tpl.closureRequirement)) continue

            var score = ProtractorMath.similarity(candidateVector, entry.vector, tpl.orientationMode)
            var channel = RecognitionChannel.Protractor
            if (tpl.directionChain.isNotEmpty() && tpl.directionChain == chain) {
                score = (score + config.directionChainBoost).coerceAtMost(1f)
                channel = RecognitionChannel.DirectionChain
            }

            val existing = bestById[tpl.id]
            if (existing == null || score > existing.second) {
                bestById[tpl.id] = Triple(tpl, score, channel)
            }
        }

        for ((_, triple) in bestById) {
            val (tpl, score, channel) = triple
            if (score > bestScore) {
                runnerUpScore = bestScore
                bestScore = score
                bestTemplate = tpl
                bestChannel = channel
            } else if (score > runnerUpScore) {
                runnerUpScore = score
            }
        }

        val winner = bestTemplate
        if (winner == null || bestScore < config.minScoreThreshold) {
            return GestureRecognitionResult.NoMatch(
                reason = RejectionReason.BelowThreshold,
                bestScore = bestScore,
                bestCandidateId = winner?.id,
                directionChain = chain,
            )
        }

        return GestureRecognitionResult.Matched(
            templateId = winner.id,
            displayName = winner.displayName,
            symbol = winner.symbol,
            score = bestScore,
            channel = bestChannel,
            directionChain = chain,
            runnerUpScore = runnerUpScore,
        )
    }

    private fun satisfiesClosure(stroke: GestureStroke, requirement: ClosureRequirement): Boolean {
        val ratio = stroke.closureRatio()
        return when (requirement) {
            ClosureRequirement.Any -> true
            ClosureRequirement.ClosedOnly -> ratio <= config.closedLoopMaxRatio
            ClosureRequirement.OpenOnly -> ratio >= config.openStrokeMinRatio
        }
    }

    private fun prepare(templates: List<GestureTemplate>): List<PreparedTemplate> =
        templates.map { tpl ->
            PreparedTemplate(
                template = tpl,
                vector = ProtractorMath.vectorize(tpl.stroke, config.sampleCount),
            )
        }
}
