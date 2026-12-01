package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ShiftCard
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.NightSlate
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * MANDATORY DROWSY DRIVING SAFETY GUARDRAIL (Section 11):
 * Shown immediately if user flags drowsy driving or rates alertness = 1/5 after a night shift.
 * ZERO ads, ZERO paywall, ZERO share buttons permitted on this screen.
 */
@Composable
fun DrowsySafetyScreen(
    onStart20MinCarRest: () -> Unit,
    onConfirmSafeAcknowledge: () -> Unit
) {
    BackHandler { onConfirmSafeAcknowledge() }
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = "Drowsy driving safety alert",
            tint = AlertCoral,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.drowsy_warning_title),
            style = MaterialTheme.typography.displayLarge,
            color = AlertCoral
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.drowsy_warning_body),
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary
        )

        Spacer(Modifier.height(22.dp))

        ShiftCard(borderColor = AlertCoral.copy(alpha = 0.5f)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("IMMEDIATE SAFER OPTIONS", style = MaterialTheme.typography.labelLarge, color = AlertCoral)
                Text("1. Recline in your parked car (engine off) for a 20-minute power rest before deciding.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("2. Call a partner, coworker, or family member for a ride home.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("3. Request a rideshare or taxi instead of driving.", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onStart20MinCarRest,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("drowsy_start_20min_rest_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SleepTeal, contentColor = NightSlate)
        ) {
            Icon(Icons.Default.DirectionsCar, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start 20-Min Parked Rest Timer", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("drowsy_call_for_ride_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AlertCoral)
        ) {
            Icon(Icons.Default.Call, contentDescription = null, tint = AlertCoral)
            Spacer(Modifier.width(8.dp))
            Text("Call Someone for a Ride", color = AlertCoral, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        OutlinedButton(
            onClick = onConfirmSafeAcknowledge,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("drowsy_acknowledge_safe_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, BorderHairline)
        ) {
            Text("I am already safely home / not driving", color = TextSecondary)
        }
        }
    }
}
