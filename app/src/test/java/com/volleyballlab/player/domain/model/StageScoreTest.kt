package com.volleyballlab.player.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The result screen's per-view numbers follow the rule printed under the score. */
class StageScoreTest {
    private val skill = Skill.Serving
    private val cues = FormCueCatalog.poseCues(skill)

    /** [off] says how far outside its range each cue reads, in tolerances: 0 is inside. */
    private fun rep(index: Int, contactMs: Long, off: (FormCue) -> Float?) = RepResult(index, contactMs - 400, contactMs, contactMs + 400,
        cues.map { cue ->
            val value = off(cue)?.let { cue.target.start - cue.warnTolerance * it }
            CueScore(cue.id, value, cue.score(value))
        })

    private fun session(reps: List<RepResult>) = SessionResult("s", skill, "serve-standing-float", 1, 20_000, reps,
        angleStages = listOf(SessionAngleStage(0, CameraAngle.Side, 0, 20_000, liveRepCount = 5, validRepCount = 1, bestStreak = 1, estimatedFormScore = 100)))

    @Test fun oneGoodRepOfFiveIsNotScoredAHundred() {
        // One rep is inside every range; four are half a tolerance outside on every check.
        val session = session(List(5) { i -> rep(i, 2_000L + i * 3_000L) { if (i == 0) 0f else 0.5f } })
        val view = StageSummary.of(session, session.angleStages.single())
        assertEquals(5, view.reps)
        assertEquals(1, view.goodReps)
        assertEquals(1, view.bestRun)
        // (100 + 4 x 50) / 5 on every check.
        assertEquals(60, view.score)
        assertEquals(CoachAssessmentEngine.assess(session).overallScore, view.score)
    }

    @Test fun aRepIsCountedOnceInTheViewItsContactWasIn() {
        val session = session(listOf(rep(0, 1_000) { 0f }, rep(1, 19_900) { 0f }, rep(2, 25_000) { 0f }))
        val view = StageSummary.of(session, session.angleStages.single())
        assertEquals("the rep past the end belongs to no view here", 2, view.reps)
        assertNull("fewer than three measured reps give no score", view.score)
    }

    @Test fun oneCheckInRangeIsNotAGoodRep() {
        val sparse = rep(0, 1_000) { cue -> if (cue == cues.first()) 0f else null }
        val session = session(List(3) { sparse.copy(index = it, contactMs = 1_000L + it * 3_000L, startMs = 600L + it * 3_000L, endMs = 1_400L + it * 3_000L) })
        assertEquals(100, sparse.formScore(skill))
        assertEquals(0, StageSummary.of(session, session.angleStages.single()).goodReps)
    }

    @Test fun aCheckScoreIsTheMeanOfItsRepsAndShowsTheRepsOutsideTheRange() {
        // Four reps inside, two a fifth of a tolerance outside: (4 x 100 + 2 x 80) / 6 = 93.
        val cue = cues.first()
        val reps = List(6) { i -> rep(i, 2_000L + i * 3_000L) { c -> if (c == cue && i >= 4) 0.2f else 0f } }
        val row = ScoreBreakdown.of(CoachAssessmentEngine.assess(session(reps))).rows.first { it.cue == cue }
        assertEquals(4, row.inRange)
        assertEquals(6, row.measuredReps)
        assertEquals(93, row.score)
        assertEquals(listOf(80, 80), row.outsideScores)
        assertTrue(ScoreBreakdown.of(CoachAssessmentEngine.assess(session(reps))).rows.filter { it.cue != cue }.all { it.outsideScores.isEmpty() })
    }

    @Test fun aSessionWithNoRepsHasNothingToScore() {
        val view = StageSummary.of(session(emptyList()), session(emptyList()).angleStages.single())
        assertEquals(0, view.reps)
        assertNull(view.score)
        assertNotNull(ScoreBreakdown.of(CoachAssessmentEngine.assess(session(emptyList()))))
    }

    @Test fun aReadingThatIsNotANumberCannotCrashTheResultScreen() {
        // Rounding NaN throws, and the screen rounded every rep's score.
        val broken = rep(0, 1_000) { 0f }.let { it.copy(cueScores = it.cueScores.mapIndexed { i, score -> if (i == 0) score.copy(measured = Float.NaN, score = Float.NaN) else score }) }
        assertEquals(100, broken.formScore(skill))
        val onlyBroken = broken.copy(cueScores = broken.cueScores.map { it.copy(measured = Float.NaN, score = Float.NaN) })
        assertNull(onlyBroken.formScore(skill))
        val session = session(listOf(broken, onlyBroken.copy(index = 1, contactMs = 4_000, startMs = 3_600, endMs = 4_400)))
        assertEquals(2, StageSummary.of(session, session.angleStages.single()).reps)
        assertNull(CoachAssessmentEngine.assess(session).overallScore)
    }
}
