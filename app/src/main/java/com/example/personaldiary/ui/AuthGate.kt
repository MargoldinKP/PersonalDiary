package com.example.personaldiary.ui

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest

val Context.authDataStore by preferencesDataStore(name = "auth")

object AuthKeys {
    val pinHash = stringPreferencesKey("pin_hash")
    val pinSalt = stringPreferencesKey("pin_salt")
    val biometricsEnabled = booleanPreferencesKey("biometrics_enabled")
    val offerShown = booleanPreferencesKey("auth_offer_shown")
}

private fun sha256Hex(input: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}

private fun hashPin(pin: String, salt: String): String = sha256Hex("$pin:$salt")

@Composable
fun AuthGate(onUnlocked: @Composable () -> Unit) {
    val context = LocalContext.current
    var isUnlocked by remember { mutableStateOf(false) }
    var biometricsAvailable by remember { mutableStateOf(false) }
    var biometricsEnabled by remember { mutableStateOf(false) }
    var offerProtection by remember { mutableStateOf(false) }
    var setupMode by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val prefs = context.authDataStore.data.first()
        val pin = prefs[AuthKeys.pinHash]
        if (pin == null) {
            val shown = prefs[AuthKeys.offerShown] == true
            if (!shown) {
                offerProtection = true
                initialized = true
                return@LaunchedEffect
            } else {
                isUnlocked = true
                initialized = true
                return@LaunchedEffect
            }
        }
        val bm = BiometricManager.from(context)
        biometricsAvailable = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        ) == BiometricManager.BIOMETRIC_SUCCESS
        biometricsEnabled = prefs[AuthKeys.biometricsEnabled] == true

        if (biometricsEnabled && biometricsAvailable) {
            authenticateBiometric(context) { success -> if (success) isUnlocked = true }
        }
        initialized = true
    }

    if (!initialized) {
        return
    }

    if (isUnlocked) {
        onUnlocked()
        return
    }

    if (offerProtection) {
        OfferSecurityScreen(
            onSetup = { setupMode = true; offerProtection = false },
            onSkip = {
                runBlocking {
                    context.authDataStore.edit { it[AuthKeys.offerShown] = true }
                }
                isUnlocked = true
            }
        )
        return
    }

    if (setupMode) {
        SetupPinScreen(
            biometricsAvailable = biometricsAvailable,
            onComplete = { pin, enableBiometrics ->
                runBlocking {
                    val salt = System.currentTimeMillis().toString()
                    context.authDataStore.edit {
                        it[AuthKeys.pinSalt] = salt
                        it[AuthKeys.pinHash] = hashPin(pin, salt)
                        it[AuthKeys.biometricsEnabled] = enableBiometrics
                        it[AuthKeys.offerShown] = true
                    }
                }
                isUnlocked = true
            }
        )
        return
    }

    if (!isUnlocked) {
        UnlockScreen(
            onUnlockWithPin = { pin ->
                val ok = runBlocking {
                    val prefs = context.authDataStore.data.first()
                    val salt = prefs[AuthKeys.pinSalt] ?: return@runBlocking false
                    val stored = prefs[AuthKeys.pinHash] ?: return@runBlocking false
                    stored == hashPin(pin, salt)
                }
                if (ok) isUnlocked = true
            },
            onUnlockWithBiometrics = if (biometricsAvailable && biometricsEnabled) {
                { authenticateBiometric(context) { success -> if (success) isUnlocked = true } }
            } else null
        )
    }
}

@Composable
private fun SetupPinScreen(biometricsAvailable: Boolean, onComplete: (String, Boolean) -> Unit) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var enableBiometrics by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Настройка защиты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin1,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin1 = it },
            label = { Text("Введите PIN (до 6 цифр)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pin2,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin2 = it },
            label = { Text("Повторите PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (biometricsAvailable) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Включить биометрию")
                Checkbox(checked = enableBiometrics, onCheckedChange = { enableBiometrics = it })
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { if (pin1.isNotEmpty() && pin1 == pin2) onComplete(pin1, enableBiometrics) }, enabled = pin1.isNotEmpty() && pin1 == pin2) {
            Text("Сохранить")
        }
    }
}

@Composable
private fun UnlockScreen(onUnlockWithPin: (String) -> Unit, onUnlockWithBiometrics: (() -> Unit)?) {
    var pin by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Введите PIN", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
            label = { Text("PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onUnlockWithPin(pin) }, enabled = pin.isNotEmpty()) { Text("Разблокировать") }
            if (onUnlockWithBiometrics != null) {
                Button(onClick = onUnlockWithBiometrics) { Text("Биометрия") }
            }
        }
    }
}

@Composable
private fun OfferSecurityScreen(onSetup: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Защита дневника", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text("Вы можете установить PIN и включить вход по биометрии. Это можно сделать и позже в настройках на главном экране.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onSetup) { Text("Установить PIN") }
            Button(onClick = onSkip) { Text("Позже") }
        }
    }
}

private fun authenticateBiometric(context: Context, onResult: (Boolean) -> Unit) {
    val activity = context as? FragmentActivity ?: run { onResult(false); return }
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onResult(true)
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            onResult(false)
        }

        override fun onAuthenticationFailed() {
            onResult(false)
        }
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Вход по биометрии")
        .setNegativeButtonText("Отмена")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info)
}


