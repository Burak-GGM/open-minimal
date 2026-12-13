package org.openminimal.launcher.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The speech-recognizer request; the launcher itself never touches the microphone or the network. */
internal fun voiceSearchIntent(): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

/** Opens the system assistant's voice mode; it has no result to hand back, so it is only the fallback. */
internal fun voiceCommandIntent(): Intent = Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** The best transcript in a recognizer result, or null when the user cancelled or nothing was heard. */
internal fun voiceSearchText(resultCode: Int, data: Intent?): String? {
    if (resultCode != Activity.RESULT_OK) return null
    return data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * A callback that starts the device's speech recognizer and passes the transcript to [onText]. Without a
 * recognizer it falls back to the assistant's voice command (no transcript then), and returns null when
 * neither exists (the mic is then not shown at all).
 */
@Composable
fun rememberVoiceSearch(onText: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val current by rememberUpdatedState(onText)
    val recognizer = remember(context) { voiceSearchIntent().resolveActivity(context.packageManager) != null }
    val command = remember(context, recognizer) { !recognizer && voiceCommandIntent().resolveActivity(context.packageManager) != null }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        voiceSearchText(result.resultCode, result.data)?.let { current(it) }
    }
    if (!recognizer && !command) return null
    return remember<() -> Unit>(launcher, recognizer, context) {
        {
            runCatching {
                if (recognizer) launcher.launch(voiceSearchIntent()) else context.startActivity(voiceCommandIntent())
            }
        }
    }
}

/** Filled microphone, drawn here because the core icon set does not ship one. */
internal val MicIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Mic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3z " +
                "M17.3 11c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}
