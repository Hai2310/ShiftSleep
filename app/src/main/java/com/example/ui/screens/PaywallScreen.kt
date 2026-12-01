package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.ShiftCard
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Transparent 7-Day Trial Timeline Paywall (strict Store & Ethics compliance):
 * - Headline: "Built for your shift. 40% less than Calm."
 * - A/B Test Variants (A: 48-Hour Post-Night Recovery Plan vs B: Smart Pre-Shift Nap + Caffeine Cutoff)
 * - Clear un-dimmed X close button (no delay, no guilt-tripping copy, no fake countdowns, no fake strikethroughs)
 * - Honest feature comparison table, Restore Purchases, Terms & Privacy links
 */
@Composable
fun PaywallScreen(
    variant: String,
    onStartTrial: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    var selectedPlan by remember { mutableStateOf("annual") }
    var legalDialogTitle by remember { mutableStateOf<String?>(null) }

    val heroLead = if (variant == "B") {
        "Stop hitting the 3:00 AM wall with adaptive Pre-Shift Naps and exact Caffeine Cutoffs."
    } else {
        "Flip back to daytime in 48 hours after 3 consecutive 12-hour nights — without guessing."
    }

    val proBenefits = listOf(
        "Unlimited 4-second AI Roster Scan from Kronos, UKG, or schedule photos",
        "Smart Pre-Shift Naps that adapt from your post-nap alertness ratings + Lock Screen timer",
        "Full OLED Day Sleep Mode with hard auto-stop masking sounds & custom checklist",
        "7-day Sleep Debt tracking, 48-Hour Post-Night Flip Plans & 9:16 Night Shift Receipts",
        "Shift-timed Caffeine & Light Timeline + unlimited Shift Buddies unit crews"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Clear, immediate, un-dimmed X Close Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SleepIce.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "SHIFTSLEEP PRO",
                    style = MaterialTheme.typography.labelSmall,
                    color = SleepIce,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("paywall_close_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close paywall", tint = TextPrimary)
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "Built for your shift. 40% less than Calm.",
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = heroLead,
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary
        )

        Spacer(Modifier.height(18.dp))

        // Transparent 7-Day Trial Timeline
        ShiftCard(
            borderColor = SleepIce.copy(alpha = 0.45f),
            glowColor = SleepIce
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("TRANSPARENT 7-DAY TRIAL TIMELINE", style = MaterialTheme.typography.labelSmall, color = SleepIce)
                TimelineMilestoneRow("Today", "Unlock AI roster scan, 48h flip plans & smart naps immediately.", SleepIce)
                TimelineMilestoneRow("Day 5", "We'll remind you 2 days before your free trial ends.", SleepTeal)
                TimelineMilestoneRow("Day 7", "$39.99/year starts — cancel anytime in 1 tap via Google Play.", ShiftAmber)
            }
        }

        Spacer(Modifier.height(16.dp))

        // 5 Shift-Worker Benefits
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            proBenefits.forEach { benefit ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = SleepTeal,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(benefit, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Honest Feature Comparison Table (No brand attacks, no fake strikethroughs)
        ShiftCard {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text("Feature", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1.4f))
                    Text("ShiftSleep", style = MaterialTheme.typography.labelSmall, color = SleepIce, modifier = Modifier.weight(0.8f))
                    Text("9-to-5 Apps", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.8f))
                }
                HorizontalDivider(color = BorderHairline)
                listOf(
                    Triple("Roster import", "Yes", "No"),
                    Triple("Pre-shift nap", "Yes", "No"),
                    Triple("Day sleep mode", "Yes", "No"),
                    Triple("48h flip recovery", "Yes", "No"),
                    Triple("Annual price", "$39.99/yr", "$69.99/yr")
                ).forEach { (feat, ours, generic) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(feat, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1.4f))
                        Text(ours, style = TabularSmallStyle, color = SleepTeal, modifier = Modifier.weight(0.8f))
                        Text(generic, style = TabularSmallStyle, color = TextSecondary, modifier = Modifier.weight(0.8f))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 2 Clear Plan Cards ($39.99/year & $6.99/month)
        PlanOptionCard(
            title = "Annual • $39.99/year",
            badge = "Best for rotating rosters — 7-day free trial",
            subtext = "$3.33/mo billed annually after 7-day free trial",
            selected = selectedPlan == "annual",
            testTag = "plan_annual_card",
            onClick = { selectedPlan = "annual" }
        )
        Spacer(Modifier.height(10.dp))
        PlanOptionCard(
            title = "Monthly • $6.99/month",
            badge = null,
            subtext = "Billed monthly. Cancel anytime in Google Play.",
            selected = selectedPlan == "monthly",
            testTag = "plan_monthly_card",
            onClick = { selectedPlan = "monthly" }
        )

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = { onStartTrial(selectedPlan) },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("paywall_cta_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SleepIce, contentColor = NightSlate)
        ) {
            Text(
                text = if (selectedPlan == "annual") "Start 7-Day Free Trial" else "Subscribe for $6.99/month",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = if (selectedPlan == "annual") {
                "7-day free trial, then $39.99/year auto-renewing via Google Play unless cancelled at least 24 hours before renewal."
            } else {
                "$6.99/month auto-renewing via Google Play unless cancelled at least 24 hours before renewal."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onRestorePurchases, modifier = Modifier.testTag("paywall_restore_button")) {
                Text("Restore Purchases", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            Text("•", color = TextMuted)
            TextButton(onClick = { legalDialogTitle = "Terms of Service" }, modifier = Modifier.testTag("paywall_terms_button")) {
                Text("Terms", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            Text("•", color = TextMuted)
            TextButton(onClick = { legalDialogTitle = "Privacy Policy" }, modifier = Modifier.testTag("paywall_privacy_button")) {
                Text("Privacy", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            TextButton(onClick = onClose, modifier = Modifier.testTag("paywall_continue_free_button")) {
                Text("Continue Free", color = TextSecondary)
            }
        }
    }
    }

    if (legalDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { legalDialogTitle = null },
            containerColor = CardElevated,
            title = { Text(legalDialogTitle ?: "", color = TextPrimary) },
            text = {
                Text(
                    text = if (legalDialogTitle == "Privacy Policy") {
                        "ShiftSleep stores only your roster shifts, sleep logs, nap ratings, and anonymous crew streak counts to calculate your sleep plan. Roster photos sent to AI Roster Scan are processed only to extract shift times and are never stored or sold. You may export or permanently delete all data anytime from Settings."
                    } else {
                        "ShiftSleep is a general sleep hygiene and shift scheduling tool — NOT a medical device (non-SaMD). It does not diagnose Shift Work Sleep Disorder or insomnia, nor prescribe medications or melatonin dosages. Subscriptions renew via Google Play unless cancelled at least 24 hours before renewal."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(onClick = { legalDialogTitle = null }) {
                    Text("Close", color = SleepIce)
                }
            }
        )
    }
}

@Composable
private fun TimelineMilestoneRow(day: String, desc: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(day, style = MaterialTheme.typography.labelLarge, color = color)
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun PlanOptionCard(
    title: String,
    badge: String?,
    subtext: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) SleepIce.copy(alpha = 0.14f) else CardElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) SleepIce else BorderHairline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (badge != null) {
                Text(badge.uppercase(), style = MaterialTheme.typography.labelSmall, color = SleepTeal)
                Spacer(Modifier.height(4.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtext, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
