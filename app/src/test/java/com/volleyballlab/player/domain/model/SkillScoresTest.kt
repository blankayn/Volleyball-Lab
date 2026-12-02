package com.volleyballlab.player.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkillScoresTest {
    private fun session(id: String, skill: Skill, reps: Int, off: Float, drillId: String = "d", at: Long = 1) = SessionResult(id, skill, drillId, at, 10_000,
        List(reps) { i ->
            RepResult(i, i * 2_000L, i * 2_000L + 500, i * 2_000L + 1_000, FormCueCatalog.poseCues(skill).map { cue ->
                val value = cue.target.start - cue.warnTolerance * off
                CueScore(cue.id, value, cue.score(value))
            })
        })

    private fun drill(id: String, skill: Skill, level: DrillLevel = DrillLevel.Beginner) = Drill(id, skill, id, "", 10, 5, level)

    @Test fun eachSkillIsScoredOverAllItsSessionsByTheSessionRule() {
        // Two Setting sessions: two reps in range and two half a tolerance out pool to (2 x 100 + 2 x 50) / 4.
        val scores = SkillScores.of(listOf(session("a", Skill.Setting, 2, 0f), session("b", Skill.Setting, 2, .5f),
            session("c", Skill.Receiving, 3, 0f), session("empty", Skill.Serving, 0, 0f)))
        assertEquals(listOf(Skill.Receiving, Skill.Setting), scores.map { it.skill })
        val setting = scores.single { it.skill == Skill.Setting }
        assertEquals(2, setting.sessions)
        assertEquals(4, setting.reps)
        assertEquals(75, setting.score)
        assertEquals(100, scores.single { it.skill == Skill.Receiving }.score)
        assertEquals("the points shown add up to the score", setting.score, setting.breakdown.rows.sumOf { it.points }.let { Math.round(it).toInt() })
    }

    @Test fun twoRepsAreTooFewForAScore() {
        assertNull(SkillScores.of(listOf(session("a", Skill.Serving, 2, 0f))).single().score)
    }

    @Test fun nextIsThePlansFirstUndoneDrillThenTheLowestSkill() {
        val set = drill("set-wall-reps", Skill.Setting)
        val pass = drill("receive-wall-platform", Skill.Receiving)
        val passHard = drill("receive-serve-to-target", Skill.Receiving, DrillLevel.Intermediate)
        val open = listOf(set, pass, passHard)
        val plan = AthletePlan("p", 1_000, AthleteAnalysis("Plan", practices = listOf(PlannedPractice("Day", listOf(
            PlannedDrill(set.id, 2, 10, "x"), PlannedDrill(pass.id, 2, 10, "x"))))))
        val scores = SkillScores.of(listOf(session("a", Skill.Setting, 3, 0f), session("b", Skill.Receiving, 3, .5f)))
        assertEquals(NextDrill(set, NextDrill.Reason.Plan), SkillScores.next(plan, scores, emptyList(), emptyList(), open, 0))
        val setDone = session("s", Skill.Setting, 1, 0f, drillId = set.id, at = 5_000)
        assertEquals(pass, SkillScores.next(plan, scores, listOf(setDone), emptyList(), open, 0)!!.drill)
        val passDone = session("r", Skill.Receiving, 1, 0f, drillId = pass.id, at = 5_000)
        val after = SkillScores.next(plan, scores, listOf(setDone, passDone), emptyList(), open, 0)!!
        assertEquals(NextDrill(pass, NextDrill.Reason.LowestScore, 50), after)
        assertEquals("no plan", NextDrill(pass, NextDrill.Reason.LowestScore, 50), SkillScores.next(null, scores, emptyList(), emptyList(), open, 0))
        assertNull(SkillScores.next(null, emptyList(), emptyList(), emptyList(), open, 0))
    }
}
