package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.LocalUserAccount
import com.example.ui.OtpSessionUiState
import com.example.ui.components.DigitsInputTransformation
import com.example.ui.components.ProtonOutlinedTextField
import com.example.ui.components.ProtonSecureOutlinedTextField
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian
import com.google.firebase.auth.FirebaseUser

@Composable
fun ProfileAccountScreen(
    activeUser: LocalUserAccount?,
    authFeedback: String?,
    otpState: OtpSessionUiState,
    cloudUser: FirebaseUser? = null,
    isAdminVerified: Boolean = false,
    isGoogleSignInLoading: Boolean = false,
    cloudSyncStatus: String? = null,
    onGoogleSignIn: (android.content.Context) -> Unit = {},
    onGoogleSignOut: (android.content.Context) -> Unit = {},
    onRehydrateCloud: () -> Unit = {},
    onOpenAdminDashboard: () -> Unit = {},
    onRegister: (String, String, String, String, String) -> Unit,
    onLogin: (String, String) -> Unit,
    onRequestOtp: (String) -> Unit,
    onSubmitOtp: (String) -> Unit,
    onRecoverPassword: (String, String) -> Unit,
    onChangePassword: (String, String, String) -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0: Register, 1: Login, 2: Reset Password
    val fullNameState = rememberTextFieldState()
    val emailState = rememberTextFieldState()
    val phoneState = rememberTextFieldState()

    // Separate TextFieldState instances for each password workflow so visibility & text never clash
    val regPasswordState = rememberTextFieldState()
    val regConfirmPasswordState = rememberTextFieldState()
    val loginPasswordState = rememberTextFieldState()
    val resetPasswordState = rememberTextFieldState()

    val otpStateInput = rememberTextFieldState()
    val otpDigitsFilter = remember { DigitsInputTransformation(maxLength = 6) }
    var showPolicyDialog by remember { mutableStateOf(false) }

    val nameKeyboardOpts = remember {
        KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next
        )
    }
    val emailKeyboardOpts = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        )
    }
    val phoneKeyboardOpts = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Phone,
            imeAction = ImeAction.Next
        )
    }
    val passwordNextOpts = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next
        )
    }
    val passwordDoneOpts = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done
        )
    }
    val otpKeyboardOpts = remember {
        KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        )
    }

    if (showPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPolicyDialog = false },
            title = { Text("Privacy Policy & Terms", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "PROTON 2.0 Privacy & Security Summary:\n" +
                        "• Passwords are salted & hashed with PBKDF2-HMAC-SHA256; never stored or logged in plaintext.\n" +
                        "• Microphone audio is never recorded in the background.\n" +
                        "• Trading charts & paper trades are strictly educational.\n" +
                        "• You may permanently delete your account & local history anytime.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { showPolicyDialog = false }) { Text("Close", style = MaterialTheme.typography.labelLarge) } }
        )
    }

    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Account, Cloud DB & Security", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)

        // Permanent Cloud Customer Database (Google Sign-In + Firestore Enterprise)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, if (cloudUser != null) TerminalGreen else NeonViolet),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_cloud_sync_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (cloudUser != null) "Cloud Database Connected" else "Cloud Customer Database (Firestore)",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (cloudUser != null) TerminalGreen else NeonViolet
                )
                if (cloudUser != null) {
                    Text(
                        text = "Signed in: ${cloudUser.displayName ?: "PROTON User"} (${cloudUser.email ?: cloudUser.uid})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!cloudSyncStatus.isNullOrBlank()) {
                        Text(
                            text = cloudSyncStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRehydrateCloud,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidObsidian),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("rehydrate_cloud_button")
                        ) {
                            Text("Sync & Restore Data", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { onGoogleSignOut(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("google_sign_out_button")
                        ) {
                            Text("Sign Out Cloud", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (isAdminVerified) {
                        Button(
                            onClick = onOpenAdminDashboard,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_open_admin_button")
                        ) {
                            Text("Open Admin Console", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    Text(
                        text = "Sign in with Google to persist and restore your payout destinations, sales history, withdrawals, ledger, and audit logs across reinstalls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onGoogleSignIn(context) },
                        enabled = !isGoogleSignInLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidObsidian),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isGoogleSignInLoading) {
                            CircularProgressIndicator(
                                color = VoidObsidian,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        if (activeUser != null) {
            val editNameState = rememberTextFieldState(activeUser.fullName)
            val editPhoneState = rememberTextFieldState(activeUser.phone)
            val currentPwState = rememberTextFieldState()
            val newPwState = rememberTextFieldState()
            val confirmNewPwState = rememberTextFieldState()

            LaunchedEffect(activeUser.userId) {
                if (editNameState.text.toString() != activeUser.fullName) {
                    editNameState.setTextAndPlaceCursorAtEnd(activeUser.fullName)
                }
                if (editPhoneState.text.toString() != activeUser.phone) {
                    editPhoneState.setTextAndPlaceCursorAtEnd(activeUser.phone)
                }
            }

            val isTrialExpired = remember(activeUser.premiumActive, activeUser.trialExpiryEpochMs) {
                !activeUser.premiumActive && activeUser.trialExpiryEpochMs <= System.currentTimeMillis()
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(activeUser.fullName, style = MaterialTheme.typography.titleLarge, color = ElectricCyan)
                    Text("Email: ${activeUser.email}", style = MaterialTheme.typography.bodyMedium)
                    Text("Phone: ${activeUser.phone}", style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        color = if (isTrialExpired) AlertCrimson.copy(alpha = 0.14f) else CautionAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isTrialExpired) AlertCrimson else CautionAmber)
                    ) {
                        Text(
                            text = if (isTrialExpired) {
                                "Trial Expired • ${activeUser.verificationStatus}"
                            } else {
                                "Status: ${activeUser.verificationStatus}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isTrialExpired) AlertCrimson else CautionAmber,
                            modifier = Modifier.padding(8.dp)
                        )
                    }

                    // Isolated OTP countdown controls so 1-second ticks never recompose the input fields
                    OtpVerificationSection(
                        otpState = otpState,
                        otpInputState = otpStateInput,
                        otpDigitsFilter = otpDigitsFilter,
                        otpKeyboardOpts = otpKeyboardOpts,
                        onRequestOtp = onRequestOtp,
                        onSubmitOtp = onSubmitOtp
                    )
                }
            }

            // Profile Editing Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Edit Profile", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                    ProtonOutlinedTextField(
                        state = editNameState,
                        label = { Text("Full Name") },
                        keyboardOptions = nameKeyboardOpts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_edit_name_input")
                    )
                    ProtonOutlinedTextField(
                        state = editPhoneState,
                        label = { Text("Phone Number (+91...)") },
                        keyboardOptions = phoneKeyboardOpts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_edit_phone_input")
                    )
                    Button(
                        onClick = {
                            onUpdateProfile(
                                editNameState.text.toString(),
                                editPhoneState.text.toString()
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_profile_button")
                    ) {
                        Text("Save Profile", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Change Password Card (3 independent Show/Hide toggles)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Change Password", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                    ProtonSecureOutlinedTextField(
                        state = currentPwState,
                        toggleTestTag = "change_current_pw_visibility_toggle",
                        label = { Text("Current Password") },
                        keyboardOptions = passwordNextOpts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_current_pw_input")
                    )
                    ProtonSecureOutlinedTextField(
                        state = newPwState,
                        toggleTestTag = "change_new_pw_visibility_toggle",
                        label = { Text("New Password (8+ chars, 1 digit, 1 upper)") },
                        keyboardOptions = passwordNextOpts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_new_pw_input")
                    )
                    ProtonSecureOutlinedTextField(
                        state = confirmNewPwState,
                        toggleTestTag = "change_confirm_pw_visibility_toggle",
                        label = { Text("Confirm New Password") },
                        keyboardOptions = passwordDoneOpts,
                        onKeyboardAction = {
                            onChangePassword(
                                currentPwState.text.toString(),
                                newPwState.text.toString(),
                                confirmNewPwState.text.toString()
                            )
                            currentPwState.clearText()
                            newPwState.clearText()
                            confirmNewPwState.clearText()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_confirm_pw_input")
                    )
                    Button(
                        onClick = {
                            onChangePassword(
                                currentPwState.text.toString(),
                                newPwState.text.toString(),
                                confirmNewPwState.text.toString()
                            )
                            currentPwState.clearText()
                            newPwState.clearText()
                            confirmNewPwState.clearText()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("change_password_button")
                    ) {
                        Text("Update Password")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("logout_button")
                ) { Text("Logout") }
                Button(
                    onClick = onDeleteAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = VoidObsidian),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("delete_account_button")
                ) { Text("Delete Account") }
            }
        } else {
            // Registration / Login / Reset Password
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { mode = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_mode_register")
                ) { Text("Register") }
                OutlinedButton(
                    onClick = { mode = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_mode_login")
                ) { Text("Login") }
                OutlinedButton(
                    onClick = { mode = 2 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_mode_reset")
                ) { Text("Reset") }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mode == 0) {
                        ProtonOutlinedTextField(
                            state = fullNameState,
                            label = { Text("Full Name") },
                            keyboardOptions = nameKeyboardOpts,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_fullname_input")
                        )
                    }
                    ProtonOutlinedTextField(
                        state = emailState,
                        label = { Text("Email Address") },
                        keyboardOptions = emailKeyboardOpts,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_email_input")
                    )
                    if (mode == 0) {
                        ProtonOutlinedTextField(
                            state = phoneState,
                            label = { Text("Phone (+91...)") },
                            keyboardOptions = phoneKeyboardOpts,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_phone_input")
                        )
                    }

                    when (mode) {
                        0 -> {
                            ProtonSecureOutlinedTextField(
                                state = regPasswordState,
                                toggleTestTag = "register_password_visibility_toggle",
                                label = { Text("Registration Password") },
                                keyboardOptions = passwordNextOpts,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_password_input")
                            )
                            ProtonSecureOutlinedTextField(
                                state = regConfirmPasswordState,
                                toggleTestTag = "register_confirm_password_visibility_toggle",
                                label = { Text("Confirm Password") },
                                keyboardOptions = passwordDoneOpts,
                                onKeyboardAction = {
                                    onRegister(
                                        fullNameState.text.toString(),
                                        emailState.text.toString(),
                                        phoneState.text.toString(),
                                        regPasswordState.text.toString(),
                                        regConfirmPasswordState.text.toString()
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_confirm_password_input")
                            )
                        }
                        1 -> {
                            ProtonSecureOutlinedTextField(
                                state = loginPasswordState,
                                toggleTestTag = "login_password_visibility_toggle",
                                label = { Text("Login Password") },
                                keyboardOptions = passwordDoneOpts,
                                onKeyboardAction = {
                                    onLogin(emailState.text.toString(), loginPasswordState.text.toString())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_password_input")
                            )
                        }
                        else -> {
                            ProtonSecureOutlinedTextField(
                                state = resetPasswordState,
                                toggleTestTag = "reset_password_visibility_toggle",
                                label = { Text("New Password (8+ chars, 1 digit, 1 upper)") },
                                keyboardOptions = passwordDoneOpts,
                                onKeyboardAction = {
                                    onRecoverPassword(emailState.text.toString(), resetPasswordState.text.toString())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_password_input")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when (mode) {
                                0 -> onRegister(
                                    fullNameState.text.toString(),
                                    emailState.text.toString(),
                                    phoneState.text.toString(),
                                    regPasswordState.text.toString(),
                                    regConfirmPasswordState.text.toString()
                                )
                                1 -> onLogin(emailState.text.toString(), loginPasswordState.text.toString())
                                else -> onRecoverPassword(emailState.text.toString(), resetPasswordState.text.toString())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidObsidian),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("auth_submit_button")
                    ) {
                        Text(
                            when (mode) {
                                0 -> "Create Account (PBKDF2 Hashed)"
                                1 -> "Sign In"
                                else -> "Reset Password"
                            }
                        )
                    }
                }
            }
        }

        if (authFeedback != null) {
            Text(authFeedback, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
        }

        OutlinedButton(
            onClick = { showPolicyDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("View Privacy Policy & Terms")
        }
    }
}

@Composable
private fun OtpVerificationSection(
    otpState: OtpSessionUiState,
    otpInputState: androidx.compose.foundation.text.input.TextFieldState,
    otpDigitsFilter: DigitsInputTransformation,
    otpKeyboardOpts: KeyboardOptions,
    onRequestOtp: (String) -> Unit,
    onSubmitOtp: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onRequestOtp("Email") },
                enabled = otpState.cooldownSecondsRemaining == 0,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (otpState.cooldownSecondsRemaining > 0) "Wait ${otpState.cooldownSecondsRemaining}s" else "Email OTP")
            }
            OutlinedButton(
                onClick = { onRequestOtp("SMS") },
                enabled = otpState.cooldownSecondsRemaining == 0,
                modifier = Modifier.weight(1f)
            ) {
                Text("SMS OTP")
            }
        }

        if (otpState.otpRequested) {
            val otpExpired = otpState.expirySecondsRemaining == 0
            Text(
                text = if (otpExpired) {
                    "Authentication OTP expired. Tap Email OTP or SMS OTP to retry."
                } else {
                    "Expires in ${otpState.expirySecondsRemaining}s • Attempts ${otpState.attemptsUsed}/${otpState.maxAttempts}"
                },
                style = if (otpExpired) MaterialTheme.typography.labelSmall else LocalProtonNumericTypography.current.dateTime,
                color = if (otpExpired) AlertCrimson else ElectricBlue
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProtonOutlinedTextField(
                    state = otpInputState,
                    inputTransformation = otpDigitsFilter,
                    label = { Text("6-digit OTP") },
                    keyboardOptions = otpKeyboardOpts,
                    onKeyboardAction = { onSubmitOtp(otpInputState.text.toString()) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("otp_input_field")
                )
                Button(onClick = { onSubmitOtp(otpInputState.text.toString()) }) { Text("Verify") }
            }
        }
        if (otpState.statusMessage != null) {
            Text(otpState.statusMessage, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
        }
    }
}
