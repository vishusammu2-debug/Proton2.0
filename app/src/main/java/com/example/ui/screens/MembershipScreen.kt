package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.LocalUserAccount
import com.example.domain.model.UpiPaymentOrder
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun MembershipScreen(
    activeUser: LocalUserAccount?,
    upiOrders: List<UpiPaymentOrder>,
    paymentFeedback: String?,
    onInitiateUpiCheck: (String) -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateDataRewards: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val beneficiaryUpi = stringResource(R.string.upi_beneficiary_id)
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val mono = LocalProtonMonoTypography.current
    val numeric = LocalProtonNumericTypography.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("PROTON Premium & Trial", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)

        // Free Trial Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("1-Month Free Trial Status", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                Spacer(Modifier.height(6.dp))
                if (activeUser == null) {
                    Text("No registered session active. Register an account to start a local preview trial.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onNavigateProfile) { Text("Register / Sign In", style = MaterialTheme.typography.labelLarge) }
                } else {
                    val remainingDays = TimeUnit.MILLISECONDS.toDays(
                        (activeUser.trialExpiryEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    )
                    Text(
                        text = if (activeUser.premiumActive) "Premium Active" else if (remainingDays > 0) "Trial Active ($remainingDays days left)" else "Trial Expired",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (remainingDays > 0 || activeUser.premiumActive) TerminalGreen else CautionAmber
                    )
                    Text(
                        "Trial Expiry: ${dateFmt.format(Date(activeUser.trialExpiryEpochMs))}",
                        style = numeric.dateTime,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Security Note: Device-reinstall & clock-tamper prevention requires connecting the PROTON backend server.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CautionAmber
                    )
                }
            }
        }

        // PROTON Premium Plan Card (₹5 / 6 months, manual renewal)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, NeonViolet),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PROTON Premium", style = MaterialTheme.typography.titleLarge, color = ElectricCyan)
                    Text("₹5 / 6 Months", style = numeric.financialAmount, color = TerminalGreen)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "• Manual renewal only — zero auto-renewal or hidden charges\n" +
                        "• Advanced Gemini AI & multi-language neural workflows\n" +
                        "• Advanced NSE/BSE educational indicators & offline notes\n" +
                        "• Authorized Reels & offline saved content vault",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))

                // Mandatory UPI Merchant Verification Warning
                Surface(
                    color = CautionAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CautionAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(stringResource(R.string.upi_warning_title), style = MaterialTheme.typography.titleSmall, color = CautionAmber)
                        Spacer(Modifier.height(4.dp))
                        Text("Proposed Beneficiary: $beneficiaryUpi", style = mono.technicalId, color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(R.string.upi_warning_body), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { onInitiateUpiCheck(beneficiaryUpi) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upi_create_order_button")
                ) {
                    Text("Generate Order ID & Check UPI Setup (₹5)", style = MaterialTheme.typography.labelLarge)
                }

                if (paymentFeedback != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(paymentFeedback, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                }
            }
        }

        // PROTON AI Data Rewards Entry (Separate from ₹5 / 6-month subscription)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ElectricCyan),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PROTON AI Data Rewards", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                Text(
                    text = "Voluntary research surveys, consented anonymized feedback & connectivity education with 70% customer / 20% platform / 10% ops allocation. Separate from ₹5 / 6-month Premium.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onNavigateDataRewards,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("membership_open_rewards_button")
                ) {
                    Text(
                        text = "Open PROTON AI Data Rewards",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Order & Receipt History
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Payment & Receipt History", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                Spacer(Modifier.height(6.dp))
                if (upiOrders.isEmpty()) {
                    Text("No payment orders yet. Never activates Premium from screenshots or manual UTRs.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    upiOrders.forEach { order ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Order: ${order.orderId}", style = mono.technicalId, color = ElectricCyan)
                                Text("₹${order.amountInr} • ${order.durationMonths} months • ${order.beneficiaryUpiId}", style = mono.technicalSmall)
                                Text(order.status.label, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                                Text(order.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
