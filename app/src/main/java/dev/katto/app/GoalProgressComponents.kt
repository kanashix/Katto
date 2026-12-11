package dev.katto.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun goalProgressPercent(goal:Goal):Int = if(goal.target>0) ((goal.saved.coerceIn(0,goal.target)*100)/goal.target).toInt() else 0
fun goalProgress(goal:Goal):Float = if(goal.target>0) (goal.saved.toDouble()/goal.target).coerceIn(0.0,1.0).toFloat() else 0f
fun goalPlanDescription(goal: Goal, today: LocalDate = LocalDate.now()): String =
    describeGoalPlan(GoalFundingPlan.calculate(goal, today))

private fun describeGoalPlan(plan: GoalPlan): String = when (plan.status) {
        GoalPlanStatus.NO_DEADLINE -> "Sem prazo definido"
        GoalPlanStatus.COMPLETED -> "Objetivo alcançado"
        GoalPlanStatus.OVERDUE -> "Prazo encerrado · faltam ${money(plan.remaining)}"
        GoalPlanStatus.ACTIVE -> "Faltam ${money(plan.remaining)} · ${money(requireNotNull(plan.monthly))} por mês durante ${plan.months} ${if(plan.months==1) "mês" else "meses"}"
}
@Composable fun GoalProgressCard(goal:Goal,onDeposit:()->Unit,onEdit:()->Unit) {
    val plan = GoalFundingPlan.calculate(goal)
    val ratio=goalProgress(goal)
    val motionScale = LocalKattoMotionScale.current
    val animated by animateFloatAsState(
        targetValue = ratio,
        animationSpec = if (motionScale == 0f) snap() else MotionTokens.settle(),
        label = "Progresso da meta",
    )
    val date=goal.targetDate.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }
    val percent=goalProgressPercent(goal)
    KattoPanel {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(Space.xs)) {
                Text(goal.name,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                Text(date?.let { "Prazo: $it" } ?: "Reserva sem prazo",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick=onEdit,modifier=Modifier.size(Space.xxl).kattoFocusRing(CircleShape)) { Icon(kattoIconVector("edit"),contentDescription="Editar ${goal.name}") }
        }
        Text("${money(goal.saved)} de ${money(goal.target)}",style=MaterialTheme.typography.titleLarge.withTabularDigits())
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth().height(Space.sm).clip(CircleShape).background(colors.outlineVariant).semantics {
            contentDescription="Progresso de ${goal.name}: $percent por cento, ${money(goal.saved)} de ${money(goal.target)}"
            progressBarRangeInfo=ProgressBarRangeInfo(ratio,0f..1f)
        }) {
            Box(Modifier.matchParentSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                scaleX = animated.coerceIn(0f, 1f)
            }.background(colors.primary, CircleShape))
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text("$percent% guardado", style = MaterialTheme.typography.labelLarge)
            Text(
                if (plan.status == GoalPlanStatus.NO_DEADLINE) "Faltam ${money(plan.remaining)}" else describeGoalPlan(plan),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (plan.status == GoalPlanStatus.ACTIVE) Text("Inclui este mês. Sem rendimentos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick=onDeposit,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).kattoFocusRing(CircleShape)) { Text("Guardar ou resgatar") }
    }
}
