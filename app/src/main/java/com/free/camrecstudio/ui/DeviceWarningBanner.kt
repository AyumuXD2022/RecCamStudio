package com.free.camrecstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.capture.DeviceHealth
import com.free.camrecstudio.capture.HeatLevel
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary

/**
 * Aviso de batería baja y/o teléfono caliente mientras se graba o transmite.
 * No aparece si no hay nada que avisar.
 */
@Composable
fun DeviceWarningBanner(health: DeviceHealth?, modifier: Modifier = Modifier) {
    if (health == null || !health.hasWarning) return

    val messages = buildList {
        if (health.lowBattery) {
            add(stringResource(R.string.battery_low_warning, health.batteryPercent))
        }
        when (health.heat) {
            HeatLevel.HOT -> add(stringResource(R.string.heat_hot_warning))
            HeatLevel.WARM -> add(stringResource(R.string.heat_warm_warning))
            HeatLevel.NORMAL -> {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .border(1.dp, RecordRed, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        messages.forEachIndexed { i, msg ->
            if (i > 0) Spacer(Modifier.height(6.dp))
            Text(
                "⚠ $msg",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
