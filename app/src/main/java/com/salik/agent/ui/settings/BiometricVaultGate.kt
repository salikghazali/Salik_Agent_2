package com.salik.agent.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.LocalGlassTokens

@Composable
fun VaultBiometricLockGate(
    language: AppLanguage,
    availability: BiometricAvailability,
    errorMessage: String?,
    onBack: () -> Unit,
    onAuthenticateClick: () -> Unit,
    onContinueWithoutBiometric: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("vault_biometric_gate"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = glass.cardFill,
                shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("vault_gate_back_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true).heightIn(min = 16.dp))

        GlassCard(
            cornerRadius = 28.dp,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(
                            brush = Brush.linearGradient(listOf(primary, secondary)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = "Fingerprint lock",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "API کی والٹ محفوظ ہے"
                        AppLanguage.HINDI -> "API की वॉल्ट लॉक है"
                        AppLanguage.ENGLISH -> "API Key Vault Locked"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = when (availability) {
                        BiometricAvailability.AVAILABLE -> when (language) {
                            AppLanguage.URDU -> "اپنی انکرپٹڈ Gemini کیز کھولنے کے لیے فنگر پرنٹ یا اسکرین لاک تصدیق کریں۔"
                            AppLanguage.HINDI -> "अपनी एन्क्रिप्टेड Gemini की देखने के लिए फ़िंगरप्रिंट या स्क्रीन लॉक से अनलॉक करें।"
                            AppLanguage.ENGLISH -> "Verify with your fingerprint or device screen lock to view and manage your encrypted API keys."
                        }
                        BiometricAvailability.NOT_ENROLLED -> when (language) {
                            AppLanguage.URDU -> "اس ڈیوائس پر فنگر پرنٹ یا اسکرین لاک سیٹ نہیں ہے۔ بہتر حفاظت کے لیے فون سیٹنگز میں بائیومیٹرک شامل کریں۔"
                            AppLanguage.HINDI -> "इस डिवाइस पर फ़िंगरप्रिंट या स्क्रीन लॉक सेट नहीं है। बेहतर सुरक्षा के लिए सेटिंग्स में बायोमेट्रिक जोड़ें।"
                            AppLanguage.ENGLISH -> "No fingerprint or screen lock is enrolled on this device yet. Set one in Android Settings for biometric protection."
                        }
                        BiometricAvailability.UNAVAILABLE -> when (language) {
                            AppLanguage.URDU -> "اس ڈیوائس پر بائیومیٹرک ہارڈ ویئر دستیاب نہیں ہے۔ آپ والٹ کھول سکتے ہیں۔"
                            AppLanguage.HINDI -> "इस डिवाइस पर बायोमेट्रिक हार्डवेयर उपलब्ध नहीं है। आप वॉल्ट खोल सकते हैं।"
                            AppLanguage.ENGLISH -> "Biometric hardware is unavailable on this device. Your keys remain encrypted with Android Keystore AES-256-GCM."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("vault_biometric_error_text")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                if (availability == BiometricAvailability.AVAILABLE) {
                    Button(
                        onClick = onAuthenticateClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.ctaFill,
                            contentColor = glass.ctaContent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("vault_biometric_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "فنگر پرنٹ سے کھولیں"
                                AppLanguage.HINDI -> "फ़िंगरप्रिंट से अनलॉक करें"
                                AppLanguage.ENGLISH -> "Unlock with Fingerprint"
                            },
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                } else {
                    Button(
                        onClick = onContinueWithoutBiometric,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.ctaFill,
                            contentColor = glass.ctaContent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("vault_unlock_fallback_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "والٹ کھولیں"
                                AppLanguage.HINDI -> "वॉल्ट खोलें"
                                AppLanguage.ENGLISH -> "Open Encrypted Vault"
                            },
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("vault_gate_cancel_button")
                ) {
                    Text(
                        text = when (language) {
                            AppLanguage.URDU -> "واپس جائیں"
                            AppLanguage.HINDI -> "वापस जाएं"
                            AppLanguage.ENGLISH -> "Go Back"
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true).heightIn(min = 24.dp))
    }
}
