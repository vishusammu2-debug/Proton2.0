package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.marketplace.DestinationVerificationStatus
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SupportTicketCategory
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.model.LocalUserAccount
import com.example.ui.AiDataRewardsUiState
import com.example.ui.components.DigitsInputTransformation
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
internal fun AiDataRewardsWalletTab(
    activeUser: LocalUserAccount?,
    uiState: AiDataRewardsUiState,
    onSaveDestination: (String?, PayoutMethodType, String, String, String, String, String, Boolean, Boolean) -> Unit,
    onDeleteDestination: (String) -> Unit,
    onRequestRewardsSweep: (PayoutDestination?) -> Unit,
    onRetryWithdrawal: (WithdrawalRecord) -> Unit,
    onReconcilePending: () -> Unit,
    onSubmitTicket: (SupportTicketCategory, String?, String, String) -> Unit
) {
    var editingDestId by rememberSaveable { mutableStateOf<String?>(null) }
    var methodType by rememberSaveable { mutableStateOf(PayoutMethodType.UPI) }
    val holderNameState = rememberTextFieldState()
    val bankAccountState = rememberTextFieldState()
    val ifscState = rememberTextFieldState()
    val upiIdState = rememberTextFieldState()
    val mobileState = rememberTextFieldState(initialText = activeUser?.phone.orEmpty())
    LaunchedEffect(activeUser?.userId, activeUser?.phone) {
        val phone = activeUser?.phone.orEmpty()
        if (mobileState.text.isBlank() && phone.isNotBlank()) {
            mobileState.edit { replace(0, length, phone) }
        }
    }
    var kycAttested by rememberSaveable { mutableStateOf(false) }
    var adultConfirmed by rememberSaveable { mutableStateOf(false) }
    var selectedDestId by rememberSaveable { mutableStateOf<String?>(null) }

    var ticketCategory by rememberSaveable { mutableStateOf(SupportTicketCategory.DELAYED_PAYOUT) }
    val ticketTxState = rememberTextFieldState()
    val ticketSubjectState = rememberTextFieldState()
    val ticketDescState = rememberTextFieldState()

    val selectedDest = remember(uiState.payoutDestinations, selectedDestId) {
        uiState.payoutDestinations.firstOrNull { it.destinationId == selectedDestId }
            ?: uiState.payoutDestinations.firstOrNull()
    }
    val mono = LocalProtonMonoTypography.current
    val numeric = LocalProtonNumericTypography.current
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val accountDigitsFilter = remember { DigitsInputTransformation(maxLength = 18) }
    val holderKeyboard = remember { KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next) }
    val bankAccKeyboard = remember { KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next) }
    val ifscKeyboard = remember { KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next) }
    val upiKeyboard = remember { KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next) }
    val phoneKeyboard = remember { KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done) }

    val wallet = uiState.walletSummary
    val availablePaise = wallet.availableFundedBalancePaise
    val thresholdMet = availablePaise >= MarketplaceEngine.MIN_WITHDRAWAL_PAISE
    val progressFraction = (availablePaise.toFloat() / MarketplaceEngine.MIN_WITHDRAWAL_PAISE.toFloat()).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Strictly Separated 3-Bucket Balance Overview
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, IceBlue),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rewards_wallet_buckets_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = IceBlue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Three-Bucket Reward Ledger", style = MaterialTheme.typography.titleMedium, color = IceBlue)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalletBucketCard(
                        label = "Pending Verification",
                        amount = MarketplaceEngine.formatPaiseToInr(wallet.pendingRewardsPaise),
                        color = CautionAmber,
                        tag = "wallet_pending_amount",
                        modifier = Modifier.weight(1f)
                    )
                    WalletBucketCard(
                        label = "Available Funded",
                        amount = MarketplaceEngine.formatPaiseToInr(wallet.availableFundedBalancePaise),
                        color = if (thresholdMet) TerminalGreen else IceBlueBright,
                        tag = "wallet_funded_amount",
                        modifier = Modifier.weight(1f)
                    )
                    WalletBucketCard(
                        label = "Successfully Paid",
                        amount = MarketplaceEngine.formatPaiseToInr(wallet.successfullyPaidRewardsPaise),
                        color = TerminalGreen,
                        tag = "wallet_paid_amount",
                        modifier = Modifier.weight(1f)
                    )
                }

                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = if (thresholdMet) TerminalGreen else IceBlue,
                    trackColor = SilverBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )

                Text(
                    text = if (thresholdMet) {
                        "Eligible for funded withdrawal sweep: ${MarketplaceEngine.formatPaiseToInr(availablePaise)}"
                    } else {
                        "Minimum ₹200.00 verified funded rewards required before withdrawal. Pending rewards never fund withdrawals."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (thresholdMet) TerminalGreen else CautionAmber
                )

                val canWithdraw = activeUser != null &&
                    uiState.backendConfigured &&
                    selectedDest?.verificationStatus == DestinationVerificationStatus.VERIFIED &&
                    selectedDest.mobileVerified &&
                    thresholdMet

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRequestRewardsSweep(selectedDest) },
                        enabled = canWithdraw,
                        colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("rewards_withdraw_button")
                    ) {
                        Text(
                            if (thresholdMet) "Withdraw ${MarketplaceEngine.formatPaiseToInr(availablePaise)}" else "Min ₹200.00 Required",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    OutlinedButton(
                        onClick = onReconcilePending,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("rewards_sync_status_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync Status", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync Status")
                    }
                }
            }
        }

        // 70 / 20 / 10 Allocation & Financial Separation Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SubtleViolet),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("70 / 20 / 10 Allocation & Financial Separation", style = MaterialTheme.typography.titleSmall, color = SubtleViolet)
                Text(
                    text = "• ${uiState.allocationConfig.customerPercent}% Customer Reward Share • ${uiState.allocationConfig.platformRevenuePercent}% Platform Revenue • ${uiState.allocationConfig.operatingCostPercent}% Operating Cost Reserve",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceBlueBright
                )
                Text(
                    text = uiState.financialSeparation.ownerPersonalBankStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = TerminalGreen
                )
                Text(
                    text = "Only verified partner-funded campaign pools credit Available Funded Balance. Unfunded withdrawals remain blocked.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Encrypted Payout Details Form
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = IceBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (editingDestId != null) "Update Payout Destination" else "Customer Bank & UPI Verification",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceBlueBright
                        )
                    }
                    if (editingDestId != null) {
                        TextButton(onClick = { editingDestId = null }) { Text("Cancel") }
                    }
                }

                Surface(
                    color = TerminalGreen.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TerminalGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = TerminalGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.data_rewards_payout_notice),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayoutMethodType.entries.forEach { method ->
                        FilterChip(
                            selected = methodType == method,
                            onClick = { methodType = method },
                            label = { Text(method.label) },
                            modifier = Modifier.testTag("rewards_payout_method_${method.name.lowercase(Locale.US)}")
                        )
                    }
                }

                ProtonOutlinedTextField(
                    state = holderNameState,
                    label = { Text("Account Holder Full Name") },
                    keyboardOptions = holderKeyboard,
                    modifier = Modifier.fillMaxWidth().testTag("rewards_holder_input")
                )
                ProtonOutlinedTextField(
                    state = bankAccountState,
                    label = { Text("Bank Account Number (9–18 digits)") },
                    inputTransformation = accountDigitsFilter,
                    keyboardOptions = bankAccKeyboard,
                    modifier = Modifier.fillMaxWidth().testTag("rewards_bank_input")
                )
                ProtonOutlinedTextField(
                    state = ifscState,
                    label = { Text("IFSC Code (e.g., HDFC0001234)") },
                    keyboardOptions = ifscKeyboard,
                    modifier = Modifier.fillMaxWidth().testTag("rewards_ifsc_input")
                )
                ProtonOutlinedTextField(
                    state = upiIdState,
                    label = { Text("UPI ID (e.g., name@oksbi)") },
                    keyboardOptions = upiKeyboard,
                    modifier = Modifier.fillMaxWidth().testTag("rewards_upi_input")
                )
                ProtonOutlinedTextField(
                    state = mobileState,
                    label = { Text("Verified Mobile Number (+91XXXXXXXXXX)") },
                    keyboardOptions = phoneKeyboard,
                    modifier = Modifier.fillMaxWidth().testTag("rewards_mobile_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = kycAttested,
                        onCheckedChange = { kycAttested = it },
                        modifier = Modifier.testTag("rewards_kyc_checkbox")
                    )
                    Text("I confirm my KYC / PAN details match this account.", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = adultConfirmed,
                        onCheckedChange = { adultConfirmed = it },
                        modifier = Modifier.testTag("rewards_payout_adult_checkbox")
                    )
                    Text("I confirm I am 18+ or have authorized guardian consent.", style = MaterialTheme.typography.labelSmall)
                }

                Button(
                    onClick = {
                        onSaveDestination(
                            editingDestId,
                            methodType,
                            holderNameState.text.toString(),
                            bankAccountState.text.toString(),
                            ifscState.text.toString(),
                            upiIdState.text.toString(),
                            mobileState.text.toString(),
                            kycAttested,
                            adultConfirmed
                        )
                        editingDestId = null
                    },
                    enabled = activeUser != null,
                    colors = ButtonDefaults.buttonColors(containerColor = SubtleViolet, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rewards_save_destination_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (editingDestId != null) "Update Encrypted Payout Details" else "Encrypt & Save Payout Details")
                }

                uiState.payoutDestinations.forEach { dest ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${dest.accountHolderName} • ${dest.methodType.label}", style = MaterialTheme.typography.titleSmall)
                                Text("Bank: ${dest.maskedAccountOrUpi} • UPI: ${dest.maskedUpiId}", style = mono.technicalSmall)
                                Text(dest.verificationStatus.label, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { selectedDestId = dest.destinationId }) {
                                        Text(if (selectedDest?.destinationId == dest.destinationId) "Selected" else "Select")
                                    }
                                    TextButton(onClick = {
                                        editingDestId = dest.destinationId
                                        methodType = dest.methodType
                                        holderNameState.edit { replace(0, length, dest.accountHolderName) }
                                        dest.ifscCode?.let { c -> ifscState.edit { replace(0, length, c) } }
                                        kycAttested = dest.kycAttested
                                        adultConfirmed = dest.adultOrGuardianConfirmed
                                    }) {
                                        Text("Edit")
                                    }
                                }
                            }
                            IconButton(onClick = { onDeleteDestination(dest.destinationId) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Destination", tint = AlertCrimson)
                            }
                        }
                    }
                }
            }
        }

        // Withdrawal History
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Withdrawal History", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                if (uiState.withdrawals.isEmpty()) {
                    Text(
                        "No reward withdrawals yet. Only verified funded payouts appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    uiState.withdrawals.forEach { w ->
                        val color = when (w.status) {
                            WithdrawalStatus.SUCCESSFUL -> TerminalGreen
                            WithdrawalStatus.PROCESSING -> IceBlue
                            WithdrawalStatus.PENDING -> CautionAmber
                            else -> AlertCrimson
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(w.withdrawalId, style = mono.technicalId, color = IceBlue)
                                    Text(w.status.label, style = MaterialTheme.typography.labelSmall, color = color)
                                }
                                Text("${MarketplaceEngine.formatPaiseToInr(w.amountPaise)} -> ${w.maskedDestination}", style = numeric.statValue)
                                Text(w.providerStatusMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(dateFmt.format(Date(w.updatedAtEpochMs)), style = numeric.dateTime, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (w.status == WithdrawalStatus.FAILED && w.retryableFailure && w.retryCount < w.maxRetries) {
                                    OutlinedButton(
                                        onClick = { onRetryWithdrawal(w) },
                                        enabled = uiState.backendConfigured,
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Text("Safe Retry (${w.retryCount + 1}/${w.maxRetries})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Support Ticket Form
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, tint = IceBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rewards Support & Complaints", style = MaterialTheme.typography.titleMedium, color = IceBlue)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportTicketCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = ticketCategory == cat,
                            onClick = { ticketCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                ProtonOutlinedTextField(
                    state = ticketTxState,
                    label = { Text("Related Submission or Withdrawal ID (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("rewards_ticket_tx_input")
                )
                ProtonOutlinedTextField(
                    state = ticketSubjectState,
                    label = { Text("Issue Subject") },
                    modifier = Modifier.fillMaxWidth().testTag("rewards_ticket_subject_input")
                )
                ProtonOutlinedTextField(
                    state = ticketDescState,
                    label = { Text("Describe the issue") },
                    modifier = Modifier.fillMaxWidth().testTag("rewards_ticket_desc_input")
                )
                Button(
                    onClick = {
                        onSubmitTicket(
                            ticketCategory,
                            ticketTxState.text.toString(),
                            ticketSubjectState.text.toString(),
                            ticketDescState.text.toString()
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rewards_submit_ticket_button")
                ) {
                    Text("Submit Support Ticket", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun WalletBucketCard(
    label: String,
    amount: String,
    color: androidx.compose.ui.graphics.Color,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = amount,
                style = LocalProtonNumericTypography.current.statValue,
                color = color,
                modifier = Modifier.testTag(tag)
            )
        }
    }
}
