package com.norsumi.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.norsumi.app.ui.components.LegalLinks
import com.norsumi.app.ui.theme.NorsumiTheme

/**
 * What the app reads and sends, before it asks for photo access. Google Play requires it: only the button is
 * a yes, and leaving is no answer. If the meaning changes, raise SettingsStore.CONSENT_VERSION.
 */
@Composable
fun ConsentScreen(server: String, onAgree: () -> Unit, onRefuse: () -> Unit) {
    val colors = NorsumiTheme.colors
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 32.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                buildAnnotatedString {
                    append("What happens to\nyour ")
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append("screenshots") }
                },
                style = MaterialTheme.typography.displaySmall,
            )
            Point(
                Icons.Outlined.PhotoLibrary, "It looks for screenshots",
                "With photos access, norsumi checks the name and folder of the images on this phone to find screenshots. " +
                    "It never opens or sends your other photos.",
            )
            Point(
                Icons.Outlined.CloudUpload, "It sends them, even when the app is closed",
                "With auto-capture on, norsumi sends every new screenshot, and when it was taken, to $server to build your library, " +
                    "even when the app is closed or not in use. Older ones go only if you import them.",
            )
            Point(
                Icons.Outlined.AutoAwesome, "AI reads them",
                "An AI service reads everything visible in each image to write its title, summary, text and category. " +
                    "On norsumi.com, AI providers may not keep your images or train on them.",
            )
            Point(
                Icons.Outlined.Lock, "You stay in control",
                "Files are stored encrypted, but the server has the key: it needs to open them for you and for the AI. " +
                    "Turn auto-capture off, or delete an item or your whole account, whenever you want.",
            )
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            Button(onClick = onAgree, modifier = Modifier.fillMaxWidth().height(54.dp), shape = CircleShape) {
                Text("Agree and continue", style = MaterialTheme.typography.titleSmall)
            }
            TextButton(onClick = onRefuse, modifier = Modifier.fillMaxWidth()) { Text("Not now", color = colors.muted) }
            LegalLinks()
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = NorsumiTheme.colors.muted)
        }
    }
}
