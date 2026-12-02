package com.volleyballlab.player.feature.coach

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.volleyballlab.player.R
import com.volleyballlab.player.VolleyballLabApplication
import com.volleyballlab.player.data.drill.DrillEntitlement
import com.volleyballlab.player.domain.model.AthleteState
import com.volleyballlab.player.domain.model.Drill
import com.volleyballlab.player.domain.model.NextDrill
import com.volleyballlab.player.domain.model.PlanRules
import com.volleyballlab.player.domain.model.Skill
import com.volleyballlab.player.domain.model.SkillScores
import com.volleyballlab.player.feature.assessment.PlanGoals
import com.volleyballlab.player.feature.assessment.PlanPractices
import com.volleyballlab.player.feature.train.result.ScoreBreakdownCard
import com.volleyballlab.player.ui.component.SkillAccentRule
import com.volleyballlab.player.ui.component.StudentCard
import com.volleyballlab.player.ui.component.VbSectionHeader
import com.volleyballlab.player.ui.theme.VbTabularNumerals
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * The player's skills on the Coach tab: each skill's score over every completed session,
 * with the same working as a session result, this week's plan, and what to train next.
 */
@Composable
internal fun CoachSkillScores(onOpenDrill: (String) -> Unit, onTakeAssessment: () -> Unit, modifier: Modifier = Modifier) {
    val container = (LocalContext.current.applicationContext as VolleyballLabApplication).container
    val sessions by container.sessionRepository.sessions.collectAsStateWithLifecycle(emptyList())
    val athlete by container.athleteAssessmentRepository.state.collectAsStateWithLifecycle(null as AthleteState?)
    val workouts by container.drillPracticeRepository.history.collectAsStateWithLifecycle(emptyList())
    val entitlement by container.drillAccessController.entitlement.collectAsStateWithLifecycle(DrillEntitlement())
    val drills by produceState(emptyList<Drill>()) {
        value = runCatching { Skill.All.flatMap { container.drillRepository.drillsFor(it) } }.getOrDefault(emptyList())
    }
    val scores = remember(sessions) { SkillScores.of(sessions) }
    val plan = athlete?.plan
    val next = remember(plan, scores, sessions, workouts, drills, entitlement) {
        SkillScores.next(plan, scores, sessions, workouts, drills.filter(entitlement::canStart), weekStart())
    }
    var showPlan by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VbSectionHeader(stringResource(R.string.coach_skills_title))
        if (next != null) NextDrillCard(next, onOpenDrill)
        StudentCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (scores.isEmpty()) {
                    Text(stringResource(R.string.coach_skills_none), style = MaterialTheme.typography.bodyMedium)
                } else {
                    // The short summary: every skill's score on one line.
                    val names = Skill.All.associateWith { skillName(it) }
                    Text(scores.joinToString(" · ") { "${names.getValue(it.skill)} ${it.score ?: "—"}" },
                        style = MaterialTheme.typography.titleSmall.merge(VbTabularNumerals), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.coach_skills_basis), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    scores.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SkillAccentRule(item.skill, height = 36)
                            Column(Modifier.weight(1f)) {
                                Text(skillName(item.skill), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.coach_skills_counts, item.sessions, item.reps), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(item.score?.toString() ?: "—", style = MaterialTheme.typography.headlineSmall.merge(VbTabularNumerals), fontWeight = FontWeight.Bold)
                        }
                        ScoreBreakdownCard(item.breakdown)
                    }
                }
                if (plan != null) {
                    OutlinedButton({ showPlan = !showPlan }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (showPlan) R.string.coach_skills_hide_plan else R.string.coach_skills_view_plan))
                    }
                    AnimatedVisibility(showPlan) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val done = remember(plan, sessions, workouts) { PlanRules.done(plan, sessions, workouts, weekStart()) }
                            PlanPractices(plan, athlete?.answers, drills.associateBy { it.id }, done, onOpenDrill)
                            PlanGoals(plan)
                        }
                    }
                } else OutlinedButton(onTakeAssessment, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.coach_skills_get_plan))
                }
            }
        }
    }
}

@Composable
private fun NextDrillCard(next: NextDrill, onOpenDrill: (String) -> Unit) {
    StudentCard(Modifier.fillMaxWidth(), onClick = { onOpenDrill(next.drill.id) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.coach_next_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(next.drill.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(when (next.reason) {
                NextDrill.Reason.Plan -> stringResource(R.string.coach_next_plan, skillName(next.drill.skill))
                NextDrill.Reason.LowestScore -> stringResource(R.string.coach_next_lowest, skillName(next.drill.skill), next.score ?: 0)
            }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button({ onOpenDrill(next.drill.id) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.coach_next_open))
            }
        }
    }
}

@Composable
private fun skillName(skill: Skill): String = stringResource(skill.displayName)

/** The start of this week, as the plan on Home counts it. */
private fun weekStart(zone: ZoneId = ZoneId.systemDefault()): Long =
    LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(WeekFields.of(Locale.getDefault()).firstDayOfWeek))
        .atStartOfDay(zone).toInstant().toEpochMilli()
