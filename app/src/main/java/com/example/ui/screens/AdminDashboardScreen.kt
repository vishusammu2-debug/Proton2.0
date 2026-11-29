package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.WithdrawalStatus
import com.example.ui.AdminDashboardUiState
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
fun AdminDashboardScreen(
    isAdminVerified: Boolean,
    uiState: AdminDashboardUiState,
    backendReachable: Boolean,
    onRefresh: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(isAdminVerified) {
        if (isAdminVerified) {
            onRefresh()
        }
    }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    if (!isAdminVerified) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_access_denied_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Access Denied",
                        tint = AlertCrimson,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.admin_dashboard_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = AlertCrimson
                    )
                    Text(
                        text = stringResource(R.string.admin_access_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onNavigateProfile,
                            colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_signin_button")
                        ) {
                            Text("Google Sign-In", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_back_button")
                        ) {
                            Text("Back")
                        }
                    }
                }
            }
        }
        return
    }

    val metrics = uiState.metrics
    val wallet = uiState.walletSummary
    val separation = uiState.financialSeparation
    val withdrawalsList = uiState.snapshot?.allWithdrawals.orEmpty()
    val auditLogs = uiState.snapshot?.recentAuditLogs.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = SubtleViolet, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.admin_dashboard_title), style = MaterialTheme.typography.headlineMedium, color = SubtleViolet)
                    Text(
                        text = "Role-Restricted • PROTON AI Data Rewards & Audit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("admin_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Admin Snapshot", tint = IceBlue)
            }
        }

        if (uiState.isLoading) {
            LinearProgressIndicator(color = SubtleViolet, modifier = Modifier.fillMaxWidth())
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            Surface(
                color = AlertCrimson.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AlertCrimson),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertCrimson,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (metrics.sandboxModeActive) {
            Surface(
                color = CautionAmber.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CautionAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_sandbox_notice")
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WarningAmber, contentDescription = "Sandbox Notice", tint = CautionAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sandbox Mode Active: Approved research partner funding & payment-provider webhooks are unconfigured. Unfunded withdrawals remain blocked.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // AI Data Rewards & Financial Separation KPIs
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SubtleViolet),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_metrics_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AI Data Rewards & Allocation (70 / 20 / 10)", style = MaterialTheme.typography.titleMedium, color = IceBlue)
                AdminMetricRow("Research Submissions (${uiState.totalSubmissionsCount})", "${uiState.pendingSubmissionsCount} Pending", CautionAmber)
                AdminMetricRow("Active Consent Records", "${uiState.activeConsentsCount}", TerminalGreen)
                AdminMetricRow("Pending Rewards Pool", MarketplaceEngine.formatPaiseToInr(wallet.pendingRewardsPaise), CautionAmber)
                AdminMetricRow("Verified Funded Customer Pool (70%)", MarketplaceEngine.formatPaiseToInr(wallet.availableFundedBalancePaise), TerminalGreen)
                AdminMetricRow("Successfully Paid Rewards", MarketplaceEngine.formatPaiseToInr(wallet.successfullyPaidRewardsPaise), TerminalGreen)
                AdminMetricRow("Platform Revenue Allocation (20%)", MarketplaceEngine.formatPaiseToInr(separation.platformRevenuePaise), IceBlueBright)
                AdminMetricRow("Operating Expenses Reserve (10%)", MarketplaceEngine.formatPaiseToInr(separation.operatingExpensesReservePaise), IceBlueBright)
                AdminMetricRow("Cloud Customers Tracked", "${metrics.totalCustomersCount}", IceBlue)
                AdminMetricRow("Audit Trail Entries", "${metrics.auditLogsCount}", MaterialTheme.colorScheme.onSurface)
                Text(
                    text = separation.ownerPersonalBankStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = TerminalGreen
                )
            }
        }

        // Database & Retention Status
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, TerminalGreen),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = TerminalGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Database, Retention & Backup Status", style = MaterialTheme.typography.titleMedium, color = TerminalGreen)
                }
                AdminMetricRow("Primary Cloud DB", "Firestore Enterprise (Named DB)", TerminalGreen)
                AdminMetricRow("Offline Cache & WAL", "Room SQLite v5 (MIGRATION_4_5)", IceBlue)
                AdminMetricRow("Financial Record Deletion", "Blocked (`allow delete: if false`)", TerminalGreen)
                AdminMetricRow("Backend Sync API", if (backendReachable) "Reachable" else "Sandbox / Unconfigured", if (backendReachable) TerminalGreen else CautionAmber)
                Text(
                    text = "Managed GCP Firestore PITR & scheduled Cloud Storage exports require enabling Blaze billing and Cloud Scheduler backup jobs in Google Cloud Console.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Withdrawal History (Cloud Snapshot)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Global Customer Payout History", style = MaterialTheme.typography.titleMedium, color = IceBlue)
                if (withdrawalsList.isEmpty()) {
                    Text(
                        text = "No cloud-wide funded reward withdrawals recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    withdrawalsList.take(20).forEach { w ->
                        val color = when (w.status) {
                            WithdrawalStatus.SUCCESSFUL -> TerminalGreen
                            WithdrawalStatus.FAILED, WithdrawalStatus.REVERSED -> AlertCrimson
                            else -> CautionAmber
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${w.withdrawalId} (${w.userId.take(8)})", style = LocalProtonMonoTypography.current.technicalId, color = IceBlue)
                                    Text(w.status.label, style = MaterialTheme.typography.labelMedium, color = color)
                                }
                                Text(
                                    "${MarketplaceEngine.formatPaiseToInr(w.amountPaise)} -> ${w.maskedDestination} • Retries ${w.retryCount}/${w.maxRetries}",
                                    style = LocalProtonNumericTypography.current.statValue
                                )
                                Text(dateFmt.format(Date(w.updatedAtEpochMs)), style = LocalProtonNumericTypography.current.dateTime, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Recent Cloud Audit Logs
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recent Immutable Audit Logs", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                if (auditLogs.isEmpty()) {
                    Text(
                        "No audit events loaded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    auditLogs.take(25).forEach { entry ->
                        Text(
                            text = "[${entry.actionType}] ${entry.summary} (${dateFmt.format(Date(entry.createdAtEpochMs))})",
                            style = LocalProtonMonoTypography.current.technicalSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricRow(label: String, value: String, valueColor: Color) {
    val isTech = value.contains("Firestore", ignoreCase = true) ||
        value.contains("Room", ignoreCase = true) ||
        value.contains("Blocked", ignoreCase = true) ||
        value.contains("Reachable", ignoreCase = true) ||
        value.contains("Sandbox", ignoreCase = true)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = if (isTech) LocalProtonMonoTypography.current.technicalId else LocalProtonNumericTypography.current.statValue,
            color = valueColor
        )
    }
}
