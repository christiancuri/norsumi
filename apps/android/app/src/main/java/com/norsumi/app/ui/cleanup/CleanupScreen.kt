package com.norsumi.app.ui.cleanup

import android.app.Activity
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.norsumi.app.R
import com.norsumi.app.cleanup.CleanupCard
import com.norsumi.app.ui.LocalContainer
import com.norsumi.app.ui.components.EmptyState
import com.norsumi.app.ui.theme.NorsumiTheme
import com.norsumi.app.ui.theme.parseHexColor

/** Swipe through screenshots, right to keep and left to delete, from the library and the phone at once. */
@Composable
fun CleanupScreen(onBack: () -> Unit, onOpenPermissions: () -> Unit) {
    val container = LocalContainer.current
    val appContext = LocalContext.current.applicationContext
    val vm: CleanupViewModel = viewModel { CleanupViewModel(container, appContext) }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }

    val prompt = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onPromptResult(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(vm) { vm.prompts.collect { prompt.launch(IntentSenderRequest.Builder(it).build()) } }

    fun leave() {
        when {
            !state.canLeave -> Unit
            state.phase == CleanupPhase.Review && state.deck.isNotEmpty() -> vm.backToSwiping()
            state.marked.isNotEmpty() && state.phase != CleanupPhase.Deleting -> confirmLeave = true
            else -> onBack()
        }
    }
    BackHandler(onBack = ::leave)
    LifecycleResumeEffect(vm) { vm.onResume(); onPauseOrDispose { } }

    Column(Modifier.fillMaxSize().background(NorsumiTheme.colors.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::leave) { Icon(Icons.Outlined.Close, "Close") }
            Text(
                if (state.phase == CleanupPhase.Swiping) "${state.decisions.size + 1} of ${state.total}" else "",
                style = MaterialTheme.typography.labelLarge, color = NorsumiTheme.colors.muted,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            if (state.phase == CleanupPhase.Swiping && state.decisions.isNotEmpty()) {
                TextButton(onClick = vm::finishSwiping) { Text("Finish") }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }
        when (state.phase) {
            CleanupPhase.Loading -> Centered { CircularProgressIndicator() }
            CleanupPhase.Error -> Centered {
                EmptyState("Can't reach norsumi", state.error.orEmpty()) { TextButton(onClick = { vm.load() }) { Text("Try again") } }
            }
            CleanupPhase.Swiping -> Swiping(state, vm, onOpenPermissions)
            CleanupPhase.Review -> Review(state, vm)
            CleanupPhase.Deleting -> Centered {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Deleting…", style = MaterialTheme.typography.bodyMedium, color = NorsumiTheme.colors.muted)
            }
            CleanupPhase.Done -> Done(state, vm, onBack)
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave without deleting?") },
            text = { Text("Nothing you marked has been deleted yet. The ones you kept stay reviewed.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text("Leave") } },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false; vm.finishSwiping() }) { Text("Review marked") }
            },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
private fun Swiping(state: CleanupState, vm: CleanupViewModel, onOpenPermissions: () -> Unit) {
    val colors = NorsumiTheme.colors
    val deckState = remember { SwipeDeckState() }
    fun press(keep: Boolean) {
        // Read the live deck: fast taps can land before the next recomposition.
        val card = vm.state.value.deck.firstOrNull() ?: return
        deckState.throwCard(card, keep)
        vm.decide(card, keep)
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        LinearProgressIndicator(
            progress = { state.decisions.size.toFloat() / state.total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(3.dp).clip(CircleShape),
            trackColor = colors.surface2, drawStopIndicator = {},
        )
        if (!state.phoneIncluded && android.os.Build.VERSION.SDK_INT >= 30) {
            Text(
                "Only your library is being cleaned. Allow all photos to clean this phone too.",
                style = MaterialTheme.typography.bodySmall, color = colors.warning, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).clickable(onClick = onOpenPermissions),
            )
        }
        SwipeDeck(state.deck, deckState, vm::uriOf, vm::decide, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp))
        Row(
            Modifier.padding(top = 4.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Filled.Close, "Delete", colors.destructive, 72.dp) { press(keep = false) }
            RoundButton(Icons.AutoMirrored.Outlined.Undo, "Undo", colors.muted, 48.dp, enabled = state.decisions.isNotEmpty(), filled = false) {
                vm.undo()?.let { deckState.bringBack(it.card, it.keep) }
            }
            RoundButton(Icons.Filled.Check, "Keep", colors.success, 72.dp) { press(keep = true) }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, size: Dp, enabled: Boolean = true, filled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) color else color.copy(alpha = 0.35f)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) tint else NorsumiTheme.colors.surface)
            .then(if (filled) Modifier else Modifier.border(1.dp, NorsumiTheme.colors.border, CircleShape))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(size * 0.45f), tint = if (filled) Color.White else tint) }
}

@Composable
private fun Review(state: CleanupState, vm: CleanupViewModel) {
    val colors = NorsumiTheme.colors
    val marked = state.marked
    val onPhone = marked.count { it.device != null }
    val inLibrary = marked.count { it.item != null }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            buildAnnotatedString {
                append("Ready to ")
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append("let go?") }
            },
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            listOfNotNull(
                if (onPhone > 0) "$onPhone on this phone" else null,
                if (inLibrary > 0) "$inLibrary in your library" else null,
            ).joinToString(" · ") + ". Tap one to keep it.",
            style = MaterialTheme.typography.bodyMedium, color = colors.muted,
        )
        state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive) }
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.weight(1f).padding(top = 16.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(marked, key = { it.key }) { card -> Thumb(card, vm, Modifier.animateItem()) }
        }
        Button(
            onClick = vm::deleteMarked,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = colors.destructive, contentColor = Color.White),
        ) { Text("Delete ${pluralStringResource(R.plurals.screenshots_count, marked.size, marked.size)}", style = MaterialTheme.typography.titleSmall) }
        Text(
            "This can't be undone.", style = MaterialTheme.typography.bodySmall, color = colors.muted,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun Thumb(card: CleanupCard, vm: CleanupViewModel, modifier: Modifier) {
    AsyncImage(
        model = card.device?.let(vm::uriOf) ?: card.item?.image?.thumbUrl,
        contentDescription = "Keep ${card.item?.title?.ifEmpty { null } ?: "screenshot"}",
        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.62f)
            .clip(RoundedCornerShape(14.dp))
            .background(parseHexColor(card.item?.image?.dominantColor))
            .border(1.dp, NorsumiTheme.colors.border, RoundedCornerShape(14.dp))
            .clickable { vm.rescue(card) },
    )
}

@Composable
private fun Done(state: CleanupState, vm: CleanupViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val touched = state.deleted > 0 || state.failed > 0
    val title = when {
        state.failed > 0 -> "Almost there"
        state.deleted > 0 || state.deck.isNotEmpty() -> "All tidy"
        else -> "Nothing to clean"
    }
    val body = buildString {
        if (touched) {
            append(pluralStringResource(R.plurals.screenshots_deleted, state.deleted, state.deleted))
            if (state.freedBytes > 0) append(" ${Formatter.formatShortFileSize(context, state.freedBytes)} freed on this phone.")
        } else if (state.deck.isNotEmpty()) {
            append("Nothing was deleted. The ${state.deck.size} you didn't get to will be here next time.")
        } else {
            append("You've reviewed every screenshot. New ones will show up here.")
        }
        if (state.failed > 0) append(" ${state.failed} couldn't be deleted from your library; try again later.")
    }
    Centered {
        EmptyState(title, body) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = onBack, shape = CircleShape) { Text("Done") }
                if (!touched && state.deck.isEmpty()) TextButton(onClick = vm::startOver) { Text("Review everything again") }
            }
        }
    }
}
