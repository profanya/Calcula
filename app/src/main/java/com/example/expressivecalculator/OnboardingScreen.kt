package com.example.expressivecalculator

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingScreen(
    lang: String,
    onLangChange: (String) -> Unit,
    designIndex: Int,
    onDesignChange: (Int) -> Unit,
    autoUpdate: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    val s = LocalStrings.current
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            s.onboardingTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = cs.primary
        )
        Text(
            s.onboardingSubtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant
        )

        Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.language,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                PillSelector(
                    options = listOf(s.langRu, s.langEn),
                    selectedIndex = if (lang == "en") 1 else 0,
                    onSelect = { idx -> onLangChange(if (idx == 1) "en" else "ru") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.designTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                PillSelector(
                    options = listOf(s.designRegular, s.designGlass),
                    selectedIndex = designIndex.coerceIn(0, 1),
                    onSelect = { idx -> onDesignChange(idx) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    s.designGlassDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        s.autoUpdate,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary
                    )
                    Text(
                        s.autoUpdateDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                Switch(checked = autoUpdate, onCheckedChange = onAutoUpdateChange)
            }
        }

        Spacer(Modifier.height(12.dp))

        MorphButton(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            containerColor = cs.primary,
            contentColor = cs.onPrimary,
            lightPress = true,
            onClick = onDone
        ) {
            Text(
                s.continueBtn,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}