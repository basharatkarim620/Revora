package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.util.Log
import com.example.R
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel

@Composable
fun AuthScreen(viewModel: ArenaXViewModel) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Login, 1: Signup

    // Auth state from ViewModel
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val googleCollisionEmail by viewModel.googleCollisionEmail.collectAsStateWithLifecycle()
    val authSuccessMessage by viewModel.authSuccessMessage.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val pendingGoogleRegistration by viewModel.pendingGoogleRegistration.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Login Form fields (preserved untouched)
    var loginEmail by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var loginPasswordVisible by remember { mutableStateOf(false) }

    // Signup Form fields (Step 2 after Google verification)
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var freeFireIgn by remember { mutableStateOf("") }
    var freeFireUid by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("SQUAD") }
    var teamName by remember { mutableStateOf("") }
    var mobileNumber by remember { mutableStateOf("") }
    var prefilledGoogleUserId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel.snackbarEvent) {
        viewModel.snackbarEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingGoogleRegistration) {
        val candidate = pendingGoogleRegistration
        if (candidate != null) {
            selectedTab = 1
            if (prefilledGoogleUserId != candidate.userId) {
                prefilledGoogleUserId = candidate.userId
                fullName = candidate.suggestedFullName
                username = candidate.suggestedUsername
            }
        } else {
            prefilledGoogleUserId = null
        }
    }

    LaunchedEffect(authSuccessMessage) {
        if (authSuccessMessage != null && selectedTab == 1 && pendingGoogleRegistration == null) {
            selectedTab = 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
    ) {
        // Background Hero Illustration
        Image(
            painter = painterResource(id = R.drawable.img_hero_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
        )

        // Gradient overlay adapting to current theme background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            appColors.background.copy(alpha = 0.55f),
                            appColors.background.copy(alpha = 0.95f),
                            appColors.background
                        ),
                        startY = 0f,
                        endY = 650f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(36.dp))

            // Logo & Title
            com.example.ui.components.RevoraLogoMark(
                sizeDp = 76
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "REV",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        letterSpacing = 1.5.sp
                    )
                )
                Text(
                    text = "ORA",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        color = FireOrange,
                        letterSpacing = 1.5.sp
                    )
                )
            }

            Text(
                text = "Find tournaments. Build your squad. Compete to win.",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = appColors.textSecondary,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Auth Tab Switcher
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = appColors.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                shape = RoundedCornerShape(12.dp)
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = FireOrange,
                            height = 2.5.dp
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            viewModel.clearAuthMessages()
                        },
                        text = {
                            Text(
                                "LOG IN",
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTab == 0) FireOrange else appColors.textSecondary
                            )
                        },
                        modifier = Modifier.testTag("tab_login")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            viewModel.clearAuthMessages()
                        },
                        text = {
                            Text(
                                "CREATE ACCOUNT",
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTab == 1) FireOrange else appColors.textSecondary
                            )
                        },
                        modifier = Modifier.testTag("tab_signup")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Diagnostic & User Feedback Cards
            if (authError != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE53935).copy(alpha = 0.14f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE53935)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Error",
                                tint = Color(0xFFE53935),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = authError!!,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = appColors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                        if (selectedTab == 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedTab = 1
                                        viewModel.clearAuthMessages()
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("CREATE ACCOUNT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FireOrange)
                                }
                                if (loginEmail.contains("@")) {
                                    OutlinedButton(
                                        onClick = { viewModel.requestPasswordReset(loginEmail) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("RESET PASSWORD", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ElectricCyan)
                                    }
                                }
                            }
                        } else if (!googleCollisionEmail.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    loginEmail = googleCollisionEmail.orEmpty()
                                    selectedTab = 0
                                    viewModel.clearAuthMessages()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_switch_to_login_on_collision"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "LOG IN WITH EMAIL & PASSWORD",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FireOrange
                                )
                            }
                        }
                    }
                }
            }

            if (authSuccessMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF4CAF50).copy(alpha = 0.14f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF4CAF50)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Success",
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = authSuccessMessage!!,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = appColors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // --- LOGIN VIEW ---
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Email Address (or Registered Username / IGN)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = appColors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = loginEmail,
                            onValueChange = {
                                loginEmail = it
                                viewModel.clearAuthMessages()
                            },
                            placeholder = { Text("Enter your registered email", color = appColors.textTertiary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = FireOrange) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_login_email"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Password",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textSecondary
                                )
                            )
                            androidx.compose.material3.TextButton(
                                onClick = { viewModel.requestPasswordReset(loginEmail) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(
                                    text = "Forgot Password?",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ElectricCyan
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = loginPassword,
                            onValueChange = {
                                loginPassword = it
                                viewModel.clearAuthMessages()
                            },
                            placeholder = { Text("Enter your password", color = appColors.textTertiary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = FireOrange) },
                            trailingIcon = {
                                IconButton(onClick = { loginPasswordVisible = !loginPasswordVisible }) {
                                    Icon(
                                        imageVector = if (loginPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (loginPasswordVisible) "Hide password" else "Show password",
                                        tint = appColors.textSecondary
                                    )
                                }
                            },
                            visualTransformation = if (loginPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_login_password"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = {
                                Log.d("ArenaX_Auth", "Login button clicked in AuthScreen")
                                viewModel.login(loginEmail.trim(), loginPassword)
                            },
                            enabled = !isAuthLoading && loginEmail.isNotBlank() && loginPassword.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("btn_submit_login"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            if (isAuthLoading) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = VoidBlack,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Text(
                                    text = "LOG IN TO REVORA",
                                    fontWeight = FontWeight.Black,
                                    color = VoidBlack,
                                    letterSpacing = 1.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = appColors.divider
                            )
                            Text(
                                text = "OR",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textTertiary
                                )
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = appColors.divider
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedButton(
                            onClick = {
                                Log.d("ArenaX_Auth", "Continue with Google (Login tab) clicked in AuthScreen")
                                viewModel.startGoogleRegistration(context)
                            },
                            enabled = !isAuthLoading,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = appColors.cardElevated,
                                contentColor = appColors.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("btn_google_login")
                        ) {
                            GoogleGLogoBadge(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_continue_with_google),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary
                                )
                            )
                        }
                    }
                }
            } else {
                // --- SIGNUP VIEW (Google Sign-In -> Esports Player Details) ---
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    AnimatedContent(
                        targetState = pendingGoogleRegistration,
                        label = "google_registration_step_transition"
                    ) { candidate ->
                        if (candidate == null) {
                            // Step 1: Verify Google Account
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.auth_google_verify_title),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricCyan
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.auth_google_verify_subtitle),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = appColors.textSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                OutlinedButton(
                                    onClick = {
                                        Log.d("ArenaX_Auth", "Continue with Google button clicked in AuthScreen")
                                        viewModel.startGoogleRegistration(context)
                                    },
                                    enabled = !isAuthLoading,
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = appColors.cardElevated,
                                        contentColor = appColors.textPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("btn_google_signup")
                                ) {
                                    if (isAuthLoading) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = FireOrange,
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        GoogleGLogoBadge(modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.auth_continue_with_google),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.textPrimary
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Your verified Gmail address is linked directly from Google — no manual email entry or password required.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = appColors.textTertiary
                                    )
                                )
                            }
                        } else {
                            // Step 2: Verified Google Account + Player Registration Details Form
                            Column(modifier = Modifier.padding(16.dp)) {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.12f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        Color(0xFF10B981).copy(alpha = 0.45f)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("card_google_verified_account")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            GoogleGLogoBadge(modifier = Modifier.size(18.dp))
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                tint = Color(0xFF10B981),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.auth_google_verified_badge),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF10B981)
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = candidate.verifiedEmail,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                color = appColors.textPrimary
                                            ),
                                            modifier = Modifier.testTag("text_google_verified_email")
                                        )
                                        TextButton(
                                            onClick = {
                                                fullName = ""
                                                username = ""
                                                prefilledGoogleUserId = null
                                                viewModel.switchGoogleRegistrationAccount(context)
                                            },
                                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                            modifier = Modifier
                                                .heightIn(min = 32.dp)
                                                .testTag("btn_switch_google_account")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.auth_google_switch_account),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ElectricCyan
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = "PLAYER IDENTITY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricCyan
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = {
                                        fullName = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Full Name") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_fullname"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Revora Username") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_username"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = "ESPORTS PLAYER DETAILS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricCyan
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = freeFireIgn,
                                    onValueChange = {
                                        freeFireIgn = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Player In-Game Name (IGN)") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = FireOrange) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_ign"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = freeFireUid,
                                    onValueChange = {
                                        freeFireUid = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Player Game UID (Account ID)") },
                                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = FireOrange) },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_uid"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = mobileNumber,
                                    onValueChange = {
                                        mobileNumber = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Mobile Number (10 digits)") },
                                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = FireOrange) },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_mobile"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = teamName,
                                    onValueChange = {
                                        teamName = it
                                        viewModel.clearAuthMessages()
                                    },
                                    label = { Text("Squad / Team Name (Optional)") },
                                    leadingIcon = { Icon(Icons.Default.Group, contentDescription = null, tint = appColors.textSecondary) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_signup_team"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = appColors.border,
                                        focusedTextColor = appColors.textPrimary,
                                        unfocusedTextColor = appColors.textPrimary
                                    ),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(18.dp))

                                Button(
                                    onClick = {
                                        Log.d("ArenaX_Auth", "Complete Google registration clicked in AuthScreen")
                                        viewModel.completeGoogleRegistration(
                                            fullName = fullName.trim(),
                                            username = username.trim(),
                                            ign = freeFireIgn.trim(),
                                            uid = freeFireUid.trim(),
                                            mode = selectedMode,
                                            teamName = teamName.trim(),
                                            mobileNumber = mobileNumber.trim()
                                        )
                                    },
                                    enabled = !isAuthLoading &&
                                        fullName.isNotBlank() &&
                                        username.isNotBlank() &&
                                        freeFireIgn.isNotBlank() &&
                                        freeFireUid.isNotBlank() &&
                                        mobileNumber.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_submit_signup"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                                ) {
                                    if (isAuthLoading) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = VoidBlack,
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Text(
                                            text = "COMPLETE REGISTRATION",
                                            fontWeight = FontWeight.Black,
                                            color = VoidBlack,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "By continuing, you agree to Revora Fair Play Policy and Esports Terms of Service.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = appColors.textTertiary,
                    fontSize = 11.sp
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(30.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun GoogleGLogoBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Google Blue arc (right & top-right)
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -35f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Green arc (bottom)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Yellow arc (left)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 150f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Google Red arc (top)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 210f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Horizontal crossbar of the 'G'
        val midY = size.height / 2f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, midY),
            end = Offset(size.width - inset, midY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}
