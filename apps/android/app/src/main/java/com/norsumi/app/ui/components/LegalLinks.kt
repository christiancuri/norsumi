package com.norsumi.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.norsumi.app.ui.theme.NorsumiTheme

const val PRIVACY_URL = "https://norsumi.com/privacy"
const val TERMS_URL = "https://norsumi.com/terms"

@Composable
fun LegalLinks(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        listOf("Privacy Policy" to PRIVACY_URL, "Terms of Service" to TERMS_URL).forEach { (label, url) ->
            TextButton(onClick = { runCatching { uri.openUri(url) } }) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = NorsumiTheme.colors.muted)
            }
        }
    }
}
