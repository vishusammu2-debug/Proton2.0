package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SupportTicketCategory
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.model.LocalUserAccount
import com.example.domain.rewards.PersonalInfoFieldType
import com.example.domain.rewards.ResearchCampaign
import com.example.domain.rewards.RewardVerificationState
import com.example.domain.rewards.RewardsCategoryTab
import com.example.domain.rewards.ConsentRecord
import com.example.ui.AiDataRewardsUiState
import com.example.ui.components.ProtonOutlinedTextField
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.MidnightBlack
import com.example.ui.theme.SilverBorder
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.TerminalGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiDataRewardsScreen(
    activeUser: LocalUserAccount?,
    uiState: AiDataRewardsUiState,
    onSubmitSurvey: (ResearchCampaign, Map<String, String>, Boolean) -> Unit,
    onSavePersonalInfo: (PersonalInfoFieldType, String, Boolean, Boolean) -> Unit,
    onWithdrawConsent: (ConsentRecord) -> Unit,
    onDeleteConsentRecord: (ConsentRecord) -> Unit,
    onRunConnectivityCheck: () -> Unit,
    onSaveDestination: (String?, PayoutMethodType, String, String, String, String, String, Boolean, Boolean) -> Unit,
    onDeleteDestination: (String) -> Unit,
    onRequestRewardsSweep: (PayoutDestination?) -> Unit,
    onRetryWithdrawal: (WithdrawalRecord) -> Unit,
    onReconcilePending: () -> Unit,
    onSubmitTicket: (SupportTicketCategory, String?, String, String) -> Unit,
    onClearFeedback: () -> Unit,
    onNavigateProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(RewardsCategoryTab.SURVEYS_RESEARCH) }
    var activeSurveyCampaign by remember { mutableStateOf<ResearchCampaign?>(null) }
    var adultSurveyConfirmed by rememberSaveable { mutableStateOf(false) }
    val surveyAnswers = remember { mutableStateMapOf<String, String>() }

    val mono = LocalProtonMonoTypography.current
    val numeric = LocalProtonNumericTypography.current
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    if (activeSurveyCampaign != null) {
        val campaign = activeSurveyCampaign!!
        AlertDialog(
            onDismissRequest = { activeSurveyCampaign = null },
            title = { Text(campaign.title, style = MaterialTheme.typography.titleMedium, color = IceBlue) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${campaign.providerName} • ${campaign.tier.planningRangeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CautionAmber
                    )
                    campaign.questions.forEach { q ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(q.prompt, style = MaterialTheme.typography.titleSmall)
                            q.options.forEach { option ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RadioButton(
                                        selected = surveyAnswers[q.questionId] == option,
                                        onClick = { surveyAnswers[q.questionId] = option }
                                    )
                                    Text(option, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = adultSurveyConfirmed,
                            onCheckedChange = { adultSurveyConfirmed = it },
                            modifier = Modifier.testTag("survey_adult_checkbox")
                        )
                        Text(
                            "I confirm I am 18+ (or have authorized parent/guardian consent) and participate voluntarily.",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitSurvey(campaign, surveyAnswers.toMap(), adultSurveyConfirmed)
                        activeSurveyCampaign = null
                        surveyAnswers.clear()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                    modifier = Modifier.testTag("survey_submit_dialog_button")
                ) {
                    Text("Submit Response")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeSurveyCampaign = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "PROTON AI DATA REWARDS",
                style = MaterialTheme.typography.headlineMedium,
                color = IceBlue
            )
            Text(
                text = "Voluntary Research Surveys • Consented Personal Info • Connectivity Education",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Honest Sandbox / Partner Disclosure
        Surface(
            color = CautionAmber.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CautionAmber),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rewards_sandbox_banner")
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = uiState.statusNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (activeUser == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, IceBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sign in to your PROTON account to track submissions, consent records & payouts.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onNavigateProfile,
                        colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                        modifier = Modifier.testTag("rewards_signin_button")
                    ) {
                        Text("Sign In")
                    }
                }
            }
        }

        if (!uiState.actionFeedback.isNullOrBlank()) {
            Surface(
                color = IceBlue.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, IceBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rewards_feedback_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.actionFeedback,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearFeedback, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss Feedback")
                    }
                }
            }
        }

        // 4 Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RewardsCategoryTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.shortLabel) },
                    modifier = Modifier.testTag("rewards_tab_${tab.name.lowercase(Locale.US)}")
                )
            }
        }

        when (selectedTab) {
            RewardsCategoryTab.SURVEYS_RESEARCH -> {
                Text("A. Surveys & Research Campaigns", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                Text(
                    text = "Display values show illustrative planning ranges only (₹2–₹20 Short, ₹10–₹100 Detailed, ₹5–₹50 Feedback). Client submissions always enter Pending Verification until partner funding is verified.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                uiState.campaigns.forEach { campaign ->
                    val alreadySubmitted = uiState.submissions.any {
                        it.campaignId == campaign.campaignId && it.verificationState != RewardVerificationState.REJECTED
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (alreadySubmitted) TerminalGreen else SilverBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("campaign_card_${campaign.campaignId}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(campaign.tier.label, style = MaterialTheme.typography.labelMedium, color = SubtleViolet)
                                Text("~${campaign.estimatedMinutes} min • Age ${campaign.minAgeRequired}+", style = mono.technicalSmall, color = IceBlueBright)
                            }
                            Text(campaign.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(campaign.providerName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(campaign.tier.planningRangeText, style = numeric.statValue, color = CautionAmber)
                            Text(campaign.status.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(campaign.eligibilitySummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Button(
                                onClick = {
                                    surveyAnswers.clear()
                                    activeSurveyCampaign = campaign
                                },
                                enabled = !alreadySubmitted,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (alreadySubmitted) TerminalGreen else IceBlue,
                                    contentColor = MidnightBlack
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_survey_${campaign.campaignId}")
                            ) {
                                Icon(
                                    imageVector = if (alreadySubmitted) Icons.Default.CheckCircle else Icons.Default.Quiz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (alreadySubmitted) "Submitted (Pending Verification)" else "Participate Voluntarily",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // Submission History
                if (uiState.submissions.isNotEmpty()) {
                    Text("Your Research Submissions", style = MaterialTheme.typography.titleMedium, color = IceBlue)
                    uiState.submissions.forEach { sub ->
                        val stateColor = when (sub.verificationState) {
                            RewardVerificationState.AVAILABLE_FUNDED, RewardVerificationState.PAID_OUT -> TerminalGreen
                            RewardVerificationState.PENDING_VERIFICATION -> CautionAmber
                            RewardVerificationState.REJECTED -> AlertCrimson
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(sub.submissionId, style = mono.technicalId, color = IceBlue)
                                    Text(sub.verificationState.label, style = MaterialTheme.typography.labelSmall, color = stateColor)
                                }
                                Text(sub.campaignTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Funded: ${MarketplaceEngine.formatPaiseToInr(sub.verifiedFundedPaise)} • Quality ${sub.qualityScore}% • ${dateFmt.format(Date(sub.createdAtEpochMs))}",
                                    style = numeric.dateTime,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(sub.statusNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            RewardsCategoryTab.PERSONAL_INFO -> {
                VoluntaryPersonalInfoSection(
                    consents = uiState.consents,
                    onSavePersonalInfo = onSavePersonalInfo,
                    onWithdrawConsent = onWithdrawConsent,
                    onDeleteConsentRecord = onDeleteConsentRecord
                )
            }

            RewardsCategoryTab.UNUSED_DATA_INFO -> {
                UnusedDataEducationSection(
                    uiState = uiState,
                    onRunConnectivityCheck = onRunConnectivityCheck
                )
            }

            RewardsCategoryTab.WALLET_PAYOUTS -> {
                AiDataRewardsWalletTab(
                    activeUser = activeUser,
                    uiState = uiState,
                    onSaveDestination = onSaveDestination,
                    onDeleteDestination = onDeleteDestination,
                    onRequestRewardsSweep = onRequestRewardsSweep,
                    onRetryWithdrawal = onRetryWithdrawal,
                    onReconcilePending = onReconcilePending,
                    onSubmitTicket = onSubmitTicket
                )
            }
        }
    }
}

@Composable
private fun VoluntaryPersonalInfoSection(
    consents: List<ConsentRecord>,
    onSavePersonalInfo: (PersonalInfoFieldType, String, Boolean, Boolean) -> Unit,
    onWithdrawConsent: (ConsentRecord) -> Unit,
    onDeleteConsentRecord: (ConsentRecord) -> Unit
) {
    var selectedField by rememberSaveable { mutableStateOf(PersonalInfoFieldType.AGE_BRACKET) }
    val infoValueState = rememberTextFieldState()
    var adultOrGuardianConfirmed by rememberSaveable { mutableStateOf(false) }
    var activeConsentSwitch by rememberSaveable { mutableStateOf(true) }
    val mono = LocalProtonMonoTypography.current
    val inputKeyboard = remember {
        KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("B. Voluntary Personal Information", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)

        Surface(
            color = AlertCrimson.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, AlertCrimson),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Sensitive Privacy Shield: PROTON strictly blocks passwords, PINs, OTPs, CVVs, IFSC/bank numbers, Aadhaar/PAN, private messages, call logs, and contact lists.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PersonalInfoFieldType.entries.forEach { field ->
                FilterChip(
                    selected = selectedField == field,
                    onClick = { selectedField = field },
                    label = { Text(field.name.replace('_', ' ')) },
                    modifier = Modifier.testTag("personal_field_${field.name.lowercase(Locale.US)}")
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(selectedField.fieldLabel, style = MaterialTheme.typography.titleSmall, color = IceBlue)
                Text("Why requested: ${selectedField.whyRequested}", style = MaterialTheme.typography.bodySmall)
                Text("Who can access: ${selectedField.whoCanAccess}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Retention: ${selectedField.retentionDays} days or until deleted", style = mono.technicalSmall, color = IceBlueBright)

                ProtonOutlinedTextField(
                    state = infoValueState,
                    label = { Text(selectedField.fieldLabel) },
                    placeholder = { Text(selectedField.examplePlaceholder) },
                    keyboardOptions = inputKeyboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_info_value_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = adultOrGuardianConfirmed,
                        onCheckedChange = { adultOrGuardianConfirmed = it },
                        modifier = Modifier.testTag("personal_adult_checkbox")
                    )
                    Text(
                        "I am 18+ or have verified parent/guardian authorization to share this non-sensitive attribute.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Grant Active Anonymized Consent", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = activeConsentSwitch,
                        onCheckedChange = { activeConsentSwitch = it },
                        modifier = Modifier.testTag("personal_consent_switch")
                    )
                }

                Button(
                    onClick = {
                        onSavePersonalInfo(
                            selectedField,
                            infoValueState.text.toString(),
                            adultOrGuardianConfirmed,
                            activeConsentSwitch
                        )
                        infoValueState.clearText()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("personal_info_save_button")
                ) {
                    Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Evaluate AI Quality & Save Voluntarily", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (consents.isNotEmpty()) {
            Text("Consent & Deletion Controls (${consents.size})", style = MaterialTheme.typography.titleMedium, color = IceBlue)
            consents.forEach { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, if (rec.consentGranted) TerminalGreen else CautionAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rec.fieldType.fieldLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (rec.consentGranted) "CONSENT ACTIVE" else "WITHDRAWN",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rec.consentGranted) TerminalGreen else CautionAmber
                            )
                        }
                        Text("Value: ${rec.providedValue} • Token: ${rec.anonymizationHash}", style = mono.technicalSmall, color = IceBlueBright)
                        Text(rec.qualityFeedback, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (rec.consentGranted) {
                                OutlinedButton(
                                    onClick = { onWithdrawConsent(rec) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("withdraw_consent_${rec.consentId}")
                                ) {
                                    Text("Withdraw Consent")
                                }
                            }
                            OutlinedButton(
                                onClick = { onDeleteConsentRecord(rec) },
                                border = BorderStroke(1.dp, AlertCrimson),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("delete_consent_${rec.consentId}")
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete Data", color = AlertCrimson)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnusedDataEducationSection(
    uiState: AiDataRewardsUiState,
    onRunConnectivityCheck: () -> Unit
) {
    val context = LocalContext.current
    val mono = LocalProtonMonoTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("C. Unused Data & Carrier Education", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CautionAmber),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Important Carrier & Safety Disclosure", style = MaterialTheme.typography.titleSmall, color = CautionAmber)
                }
                Text(
                    text = "• Regular Airtel, Jio, Vi, and BSNL mobile data packs CANNOT automatically convert into cash.\n" +
                        "• PROTON never shares your SIM bandwidth, never runs residential proxies, and never routes third-party traffic through your phone.\n" +
                        "• Use only official carrier apps/portals below to check rollover or family-sharing options.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Optional User-Initiated Connectivity Check
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, IceBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = IceBlue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Optional Device Connectivity Check", style = MaterialTheme.typography.titleSmall, color = IceBlue)
                }
                val check = uiState.connectivityCheck
                if (check != null) {
                    Text("Transport: ${check.transportLabel} • Metered: ${check.isMetered}", style = mono.technicalSmall)
                    Text("Carrier Detected: ${check.carrierDetected}", style = mono.technicalSmall, color = IceBlueBright)
                    Text(check.complianceStatement, style = MaterialTheme.typography.labelSmall, color = TerminalGreen)
                } else {
                    Text(
                        "Inspect current Wi-Fi / Cellular network state without touching personal data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onRunConnectivityCheck,
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rewards_connectivity_check_button")
                ) {
                    Icon(Icons.Default.SignalCellularAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Check Device Network Status", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Official Indian Carrier Directory
        Text("Official Indian Carrier Information", style = MaterialTheme.typography.titleMedium, color = IceBlue)
        uiState.carrierDirectory.forEach { carrier ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, SilverBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(carrier.carrierName, style = MaterialTheme.typography.titleSmall, color = IceBlueBright)
                        Text(
                            "Cash Resale: Not Supported",
                            style = MaterialTheme.typography.labelSmall,
                            color = CautionAmber
                        )
                    }
                    Text(
                        carrier.policyExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(carrier.officialInfoUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("carrier_link_${carrier.operatorId.name.lowercase(Locale.US)}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Official ${carrier.operatorId.displayName} Help")
                    }
                }
            }
        }
    }
}
