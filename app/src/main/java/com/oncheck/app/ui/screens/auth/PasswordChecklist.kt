package com.oncheck.app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.validation.PasswordCheck
import com.oncheck.app.domain.validation.PasswordRequirement
import com.oncheck.app.domain.validation.PasswordStrength

/** Checklist dos requisitos da senha. Só desenha o [PasswordCheck] que recebe: a regra é do domínio. */
@Composable
fun PasswordChecklist(
    check: PasswordCheck,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.auth_password_requirements_title),
            style = MaterialTheme.typography.labelLarge,
        )
        PasswordRequirement.entries.forEach { requirement ->
            RequirementRow(requirement = requirement, met = requirement in check.met)
        }
    }
}

@Composable
private fun RequirementRow(
    requirement: PasswordRequirement,
    met: Boolean,
) {
    val state =
        stringResource(if (met) R.string.auth_requirement_met else R.string.auth_requirement_pending)
    val color = if (met) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { stateDescription = state },
    ) {
        Icon(
            imageVector = if (met) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(requirement.labelRes()),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
    }
}

/** Barra de quatro segmentos e o nome da força. Com a senha vazia, os segmentos ficam apagados. */
@Composable
fun PasswordStrengthMeter(
    strength: PasswordStrength,
    modifier: Modifier = Modifier,
) {
    val filled = strength.segments()
    val activeColor = strength.color()
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(SEGMENTS) { index ->
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .background(
                                color = if (index < filled) activeColor else emptyColor,
                                shape = RoundedCornerShape(3.dp),
                            ),
                )
            }
        }
        strength.labelRes()?.let { label ->
            Text(
                text = stringResource(R.string.auth_strength_label, stringResource(label)),
                style = MaterialTheme.typography.bodySmall,
                color = activeColor,
            )
        }
    }
}

private const val SEGMENTS = 4

private fun PasswordStrength.segments(): Int =
    when (this) {
        PasswordStrength.NONE -> 0
        PasswordStrength.WEAK -> 1
        PasswordStrength.FAIR -> 2
        PasswordStrength.GOOD -> 3
        PasswordStrength.STRONG -> SEGMENTS
    }

@Composable
private fun PasswordStrength.color(): Color =
    when (this) {
        PasswordStrength.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrength.FAIR -> MaterialTheme.colorScheme.tertiary
        PasswordStrength.GOOD,
        PasswordStrength.STRONG,
        -> MaterialTheme.colorScheme.primary
    }
