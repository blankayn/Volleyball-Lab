package com.volleyballlab.player.domain.model

/**
 * One guided view of a session, from the saved reps only.
 *
 * The live counters are estimates made while recording; this is what the result
 * screen shows, so its counts and its score come from the same reps. A rep
 * belongs to the view its contact happened in, so a rep that ran into the turn
 * is neither dropped nor counted twice.
 */
data class StageSummary(
    val reps: Int,
    /** Reps that measured enough of the drill's checks and scored [GOOD_REP_SCORE] or more. */
    val goodReps: Int,
    val bestRun: Int,
    /** The session rule applied to this view alone, see [CoachAssessmentEngine]; null when too little was measured. */
    val score: Int?,
) {
    companion object {
        const val GOOD_REP_SCORE = 80

        fun of(session: SessionResult, stage: SessionAngleStage): StageSummary {
            val reps = session.reps.filter { it.contactMs in stage.startMs..stage.endMs }.sortedBy { it.contactMs }
            val good = reps.map { isGood(session, it) }
            var run = 0
            var best = 0
            good.forEach { run = if (it) run + 1 else 0; best = maxOf(best, run) }
            val score = if (reps.isEmpty()) null
                else CoachAssessmentEngine.assess(session.copy(reps = reps, angleStages = emptyList())).overallScore
            return StageSummary(reps.size, good.count { it }, best, score)
        }

        /** Good means measured as well as scored: one check in range is not a good rep. */
        fun isGood(session: SessionResult, rep: RepResult): Boolean {
            val score = rep.formScore(session.skill) ?: return false
            val excluded = DrillFocus.excluded(session.drillId)
            val cues = FormCueCatalog.poseCues(session.skill).filterNot { it.id in excluded }
            val expected = cues.sumOf { it.weight.toDouble() }
            val measured = cues.filter { cue -> rep.cueScores.any { it.cueId == cue.id && it.score != null } }.sumOf { it.weight.toDouble() }
            return expected > 0.0 && measured / expected + 1e-5 >= CoachAssessmentEngine.MIN_COVERAGE && score >= GOOD_REP_SCORE
        }
    }
}
