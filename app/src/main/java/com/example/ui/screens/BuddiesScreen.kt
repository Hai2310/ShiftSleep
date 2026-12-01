package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ReceiptCardGenerator
import com.example.domain.AnalyticsTracker
import com.example.domain.BuddyGroup
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.ShiftCard
import com.example.ui.components.shiftTextFieldColors
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularHeroStyle
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Shift Buddies & Viral Referral Loop ("Give 14 Days / Get 14 Days"):
 * - Create unit crew or join via 6-character invite code (synced via Firestore buddy_groups)
 * - Collective crew sleep-plan adherence streak — ZERO public leaderboards, ZERO sleep shaming
 * - Referral code sharing with max 6-month (180d) cap
 */
@Composable
fun BuddiesScreen(
    state: ShiftSleepUiState,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (String) -> Unit,
    onCheckInStreak: (BuddyGroup) -> Unit,
    onClaimReferralReward: () -> Unit
) {
    val context = LocalContext.current
    var newGroupName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Shift Buddies", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Protect recovery together with your unit crew. Shared streak only — zero public leaderboards, zero personal sleep data exposed.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Viral Loop 4: Give 14 Days / Get 14 Days Referral Card
        item {
            ShiftCard(
                containerColor = CardElevated,
                borderColor = SleepTeal.copy(alpha = 0.55f),
                glowColor = SleepTeal
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = SleepTeal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("GIVE 14 DAYS, GET 14 DAYS PRO", style = MaterialTheme.typography.labelLarge, color = SleepTeal)
                    }
                    Text(
                        text = "Invite a coworker on your shift. When they import their roster, you both get 14 free days of ShiftSleep Pro (up to 6 months max).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("YOUR CODE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(
                                text = state.profile.referralCode.ifBlank { "RN7K2P" },
                                style = TabularHeroStyle.copy(fontSize = 26.sp),
                                color = SleepIce
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SafeEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${state.profile.proBonusDays} / 180 BONUS DAYS",
                                style = TabularSmallStyle,
                                color = SafeEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    val verifiedCoworkers = remember(state.buddyGroups, state.profile.userId) {
                        state.buddyGroups
                            .filter { it.createdBy == state.profile.userId }
                            .sumOf { (it.memberCount - 1L).coerceAtLeast(0L) }
                    }
                    val maxEarnedDays = (verifiedCoworkers * 14L).coerceAtMost(180L)
                    val canClaimReferral = maxEarnedDays >= state.profile.proBonusDays + 14L && state.profile.proBonusDays < 180L

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val code = state.profile.referralCode.ifBlank { "RN7K2P" }
                                AnalyticsTracker.track("referral_link_shared", mapOf("code" to code))
                                ReceiptCardGenerator.shareTextMessage(
                                    context,
                                    "Invite Shift Buddy",
                                    "I'm using ShiftSleep to plan sleep windows & 48h flips around our 12h nights. Use code $code when you import your roster and we both get 14 days Pro free: https://shiftsleep.app/join/$code"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_referral_code_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SleepTeal, contentColor = NightSlate),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Invite Coworker", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onClaimReferralReward,
                            enabled = canClaimReferral,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("claim_referral_demo_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (canClaimReferral) SleepTeal else BorderHairline
                            )
                        ) {
                            Text(
                                text = "+14d Claim",
                                color = if (canClaimReferral) SleepTeal else TextSecondary.copy(alpha = 0.55f)
                            )
                        }
                    }

                    Text(
                        text = when {
                            state.profile.proBonusDays >= 180L -> "Maximum 180-day Pro referral bonus cap reached."
                            canClaimReferral -> "Verified coworker roster import ready — tap +14d Claim!"
                            else -> "+14d Claim unlocks only after an invited coworker joins & imports a roster (cap 180 days)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canClaimReferral) SleepTeal else TextSecondary
                    )
                }
            }
        }

        // Active Buddy Crews
        if (state.buddyGroups.isNotEmpty()) {
            item {
                Text("YOUR SHIFT CREWS (${state.buddyGroups.size})", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            items(state.buddyGroups, key = { it.inviteCode.ifBlank { it.id } }) { group ->
                ShiftCard(borderColor = SleepIce.copy(alpha = 0.4f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = SleepIce, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(group.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(
                                        text = "${group.memberCount} member(s) • Invite Code: ${group.inviteCode}",
                                        style = TabularSmallStyle,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ShiftAmber.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${group.streakDays}d STREAK",
                                    style = TabularSmallStyle,
                                    color = ShiftAmber,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onCheckInStreak(group) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sync_crew_streak_${group.inviteCode}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SleepIce, contentColor = NightSlate)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log Plan Adherence", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReceiptCardGenerator.shareTextMessage(
                                        context,
                                        "Share Crew Code",
                                        "Join our ShiftSleep crew '${group.name}' with invite code ${group.inviteCode} so we keep our recovery streak going."
                                    )
                                },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderHairline)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share invite code", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Create New Crew Card
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, tint = SleepIce, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start a Unit Crew", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        label = { Text("Crew name (e.g. 7P-7A Neuro Crew)") },
                        singleLine = true,
                        colors = shiftTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_buddy_group_input")
                    )
                    Button(
                        onClick = {
                            if (newGroupName.trim().length >= 2) {
                                onCreateGroup(newGroupName.trim())
                                newGroupName = ""
                            }
                        },
                        enabled = newGroupName.trim().length >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_buddy_group_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Create Crew & Get 6-Char Code", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Join Existing Crew via 6-char Code
        item {
            ShiftCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Join Coworker's Crew", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().take(12) },
                        label = { Text("Enter 6-character invite code (e.g. ICU7PM)") },
                        singleLine = true,
                        colors = shiftTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_buddy_code_input")
                    )
                    OutlinedButton(
                        onClick = {
                            if (joinCode.trim().length >= 6) {
                                onJoinGroup(joinCode.trim())
                                joinCode = ""
                            }
                        },
                        enabled = joinCode.trim().length >= 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("join_buddy_group_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SleepIce.copy(alpha = 0.6f))
                    ) {
                        Text("Join Crew", color = SleepIce, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
