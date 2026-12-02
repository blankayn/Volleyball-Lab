package com.volleyballlab.player.domain.model

/** One skill's score over every completed session of it, worked out like a session score. */
data class SkillScore(val skill: Skill, val sessions: Int, val reps: Int, val breakdown: ScoreBreakdown) {
    val score: Int? get() = breakdown.total
}

/** What to train next, and why. */
data class NextDrill(val drill: Drill, val reason: Reason, val score: Int? = null) {
    enum class Reason { Plan, LowestScore }
}

object SkillScores {
    /**
     * Skills with at least one completed session, in the app's skill order.
     *
     * Every rep of the skill counts once, whatever drill it came from, and the session
     * rule applies unchanged: each check is the mean of its reps' scores, a check needs
     * [CoachAssessmentEngine.MIN_REPS] measured reps, and the total needs the coverage.
     */
    fun of(sessions: List<SessionResult>): List<SkillScore> = Skill.All.mapNotNull { skill ->
        val done = sessions.filter { it.skill == skill && it.repCount > 0 }
        if (done.isEmpty()) return@mapNotNull null
        // No drill id: no drill's exclusions apply to reps pooled from several drills.
        val pooled = SessionResult("all-${skill.name}", skill, "", 0, 0, done.flatMap { it.reps })
        SkillScore(skill, done.size, pooled.repCount, ScoreBreakdown.of(CoachAssessmentEngine.assess(pooled)))
    }

    /**
     * The next planned drill not done since [sinceEpochMs]; when there is no plan or it is all
     * done, the easiest open drill of the lowest-scoring skill. Null when neither is known.
     */
    fun next(
        plan: AthletePlan?,
        scores: List<SkillScore>,
        sessions: List<SessionResult>,
        workouts: List<DrillPracticeRecord>,
        open: List<Drill>,
        sinceEpochMs: Long,
    ): NextDrill? {
        val byId = open.associateBy { it.id }
        if (plan != null) {
            val done = PlanRules.done(plan, sessions, workouts, sinceEpochMs)
            plan.analysis.practices.flatMap { it.drills }.map { it.drillId }.distinct()
                .firstOrNull { it !in done && it in byId }?.let { return NextDrill(byId.getValue(it), NextDrill.Reason.Plan) }
        }
        val lowest = scores.filter { it.score != null }.minByOrNull { it.score!! } ?: return null
        val drill = open.filter { it.skill == lowest.skill }.minByOrNull { it.level.ordinal } ?: return null
        return NextDrill(drill, NextDrill.Reason.LowestScore, lowest.score)
    }
}
