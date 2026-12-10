package com.anon.privacy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.anon.privacy.data.AnonUser
import com.anon.privacy.ui.viewmodel.AuthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(onAuthenticated: (AnonUser) -> Unit) {
    val viewModel: AuthViewModel = hiltViewModel()
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Anon Privacy",
                style = type.headlineSmall,
                color = scheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (viewModel.loginMode) {
                    "Sign in to your privacy console"
                } else {
                    "Create a protected account"
                },
                style = type.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = viewModel.loginMode,
                    onClick = { viewModel.updateLoginMode(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("Log in")
                }
                SegmentedButton(
                    selected = !viewModel.loginMode,
                    onClick = { viewModel.updateLoginMode(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("Create account")
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = viewModel.email,
                onValueChange = viewModel::updateEmail,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Email") },
                placeholder = { Text("you@example.com") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                singleLine = true,
                isError = viewModel.fieldErrors["email"] != null,
                supportingText = {
                    viewModel.fieldErrors["email"]?.let { Text(it) }
                },
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = viewModel.password,
                onValueChange = viewModel::updatePassword,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = viewModel::toggleShowPassword) {
                        Icon(
                            imageVector = if (viewModel.showPassword) {
                                Icons.Default.VisibilityOff
                            } else {
                                Icons.Default.Visibility
                            },
                            contentDescription = if (viewModel.showPassword) "Hide password" else "Show password",
                        )
                    }
                },
                visualTransformation = if (viewModel.showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                singleLine = true,
                isError = viewModel.fieldErrors["password"] != null,
                supportingText = {
                    viewModel.fieldErrors["password"]?.let { Text(it) }
                },
            )

            if (!viewModel.loginMode) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = viewModel.confirmPassword,
                    onValueChange = viewModel::updateConfirmPassword,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Confirm password") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = viewModel::toggleShowConfirm) {
                            Icon(
                                imageVector = if (viewModel.showConfirm) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = null,
                            )
                        }
                    },
                    visualTransformation = if (viewModel.showConfirm) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    isError = viewModel.fieldErrors["confirm"] != null,
                    supportingText = {
                        viewModel.fieldErrors["confirm"]?.let { Text(it) }
                    },
                )
            }

            Spacer(Modifier.height(8.dp))

            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = viewModel.remember,
                    onCheckedChange = viewModel::updateRemember,
                )
                Text(
                    text = "Remember email",
                    style = type.bodyMedium,
                    color = scheme.onSurface,
                )
            }

            viewModel.error?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = type.bodyMedium,
                    color = scheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    if (!viewModel.busy) {
                        viewModel.submit(onAuthenticated)
                    }
                },
                enabled = !viewModel.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (viewModel.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = scheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = if (viewModel.loginMode) {
                            "Continue securely"
                        } else {
                            "Create protected account"
                        },
                        style = type.labelLarge,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            TextButton(onClick = { /* terms */ }) {
                Text(
                    text = "By continuing you agree to the Terms and Privacy Policy.",
                    style = type.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
