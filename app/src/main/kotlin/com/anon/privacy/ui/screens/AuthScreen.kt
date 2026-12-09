package com.anon.privacy.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColumn
import androidx.compose.material3.SegmentedButtonItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalContentAlpha
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.anon.privacy.ui.theme.AnonColors
import com.anon.privacy.ui.theme.AnonTheme
import com.anon.privacy.ui.theme.AnonTypography
import com.anon.privacy.ui.viewmodel.AuthViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AuthScreen(onAuthenticated: (com.anon.privacy.data.AnonUser) -> Unit) {
    val viewModel: AuthViewModel = hiltViewModel()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(AnonColors.bg)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
        ) {
            // Radial-gradient glow backdrop
            BoxWithRadialGlow()

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Private by design. Protected by Anon.",
                style = AnonTypography.labelSmall.copy(
                    color = Color(AnonColors.muted),
                    fontSize = 13.sp
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xF0120F1A.toInt()),
                                Color(0xF0100E18.toInt())
                            )
                        ),
                        shape = androidx.compose.material3.RoundedCornerShape(22.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = Color(AnonColors.border),
                        shape = androidx.compose.material3.RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
                    Text(
                        text = if (viewModel.loginMode) "Welcome back" else "Create your account",
                        style = AnonTypography.headlineSmall.copy(fontSize = 22.sp),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (viewModel.loginMode) {
                            "Sign in to your protected dashboard."
                        } else {
                            "One account. Full privacy console."
                        },
                        style = AnonTypography.labelSmall.copy(
                            color = Color(AnonColors.muted),
                            fontSize = 13.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // SegmentedButton tabs
                    SegmentedButton(
                        selected = if (viewModel.loginMode) 0 else 1,
                        onValueChangeRequest = {
                            viewModel.setLoginMode(it == 0)
                        }
                    ) {
                        SegmentedButtonColumn {
                            SegmentedButtonItem(
                                value = 0,
                                onClick = { viewModel.setLoginMode(true) },
                                label = { Text(text = "Log in") }
                            )
                            SegmentedButtonItem(
                                value = 1,
                                onClick = { viewModel.setLoginMode(false) },
                                label = { Text(text = "Create account") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Email
                    OutlinedTextField(
                        value = viewModel.email,
                        onValueChange = { viewModel.setEmail(it) },
                        label = { Text(text = "Email") },
                        placeholder = { Text(text = "you@example.com") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.MailOutline,
                                contentDescription = null
                            )
                        },
                        trailingIcon = null,
                        errorText = {
                            viewModel.fieldErrors["email"]?.let {
                                Text(text = it, style = AnonTypography.labelSmall.copy(
                                    color = Color(AnonColors.danger)
                                ))
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = AnonTypography.bodyMedium.copy(color = Color(AnonColors.text))
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Password
                    OutlinedTextField(
                        value = viewModel.password,
                        onValueChange = { viewModel.setPassword(it) },
                        label = { Text(text = "Password") },
                        placeholder = {
                            Text(
                                text = if (viewModel.loginMode) "Your password" else "At least 8 characters"
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.LockOutline,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { viewModel.toggleShowPassword() }) {
                                Icon(
                                    imageVector = if (viewModel.showPassword)
                                        Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        errorText = {
                            viewModel.fieldErrors["password"]?.let {
                                Text(text = it, style = AnonTypography.labelSmall.copy(
                                    color = Color(AnonColors.danger)
                                ))
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (viewModel.showPassword) null else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = AnonTypography.bodyMedium.copy(color = Color(AnonColors.text)),
                        keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                        )
                    )

                    if (!viewModel.loginMode) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = viewModel.confirmPassword,
                            onValueChange = { viewModel.setConfirmPassword(it) },
                            label = { Text(text = "Confirm password") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.LockOutline,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = { viewModel.toggleShowConfirm() }) {
                                    Icon(
                                        imageVector = if (viewModel.showConfirm)
                                            Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            errorText = {
                                viewModel.fieldErrors["confirm"]?.let {
                                    Text(text = it, style = AnonTypography.labelSmall.copy(
                                        color = Color(AnonColors.danger)
                                    ))
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (viewModel.showConfirm) null else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = AnonTypography.bodyMedium.copy(color = Color(AnonColors.text)),
                            keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Remember me
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = viewModel.remember,
                            onCheckedChange = { viewModel.setRemember(it) },
                            colors = androidx.compose.material3.CheckboxDefaults.colors(
                                checkedColor = Color(AnonColors.purple),
                                uncheckedColor = Color(AnonColors.border)
                            )
                        )
                        Text(
                            text = "Remember me on this device",
                            style = AnonTypography.labelMedium.copy(fontSize = 13.sp)
                        )
                    }

                    // Error banner
                    viewModel.error?.let { error ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            style = AnonTypography.labelSmall.copy(
                                color = Color(AnonColors.danger),
                                fontSize = 13.sp
                            ),
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary button
                    FilledButton(
                        onClick = {
                            if (!viewModel.busy) {
                                viewModel.submit { user ->
                                    onAuthenticated(user)
                                }
                            }
                        },
                        enabled = !viewModel.busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.ButtonDefaults.filledButtonColors(
                            containerColor = Color(AnonColors.purple),
                            contentColor = Color.White
                        ),
                        shape = androidx.compose.material3.RoundedCornerShape(16.dp)
                    ) {
                        if (viewModel.busy) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = if (viewModel.loginMode) "Continue securely" else "Create protected account",
                                style = AnonTypography.labelMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.W600
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Footer terms
                    CompositionLocalProvider(
                        LocalContentAlpha provides 0.7f,
                        LocalContentColor provides Color(AnonColors.muted)
                    ) {
                        TextButton(onClick = {}) {
                            Text(
                                text = "By continuing you agree to the Terms and Privacy Policy.",
                                style = AnonTypography.labelSmall.copy(fontSize = 11.sp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxWithRadialGlow() {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .drawBehind {
                val center = size.center
                val radius = size.minDimension * 1.4f
                val brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2A1450.toInt()),
                        Color(0xFF120C1F.toInt()),
                        Color(AnonColors.bg)
                    ),
                    center = center,
                    radius = radius
                )
                drawCircle(brush = brush, center = center, radius = radius)
            }
    ) {
        // content placeholder
    }
}
