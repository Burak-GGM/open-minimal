package org.openminimal.launcher.ui.home

import org.openminimal.launcher.data.LauncherStyle

/**
 * What an open folder does to the home behind it, by style: how much it dims (a black scrim, or the style's own
 * tint for Vivid) and how far it blurs. Blur needs Android 12, the Blur setting on (the Glass default) and no
 * power saving or reduced transparency, which the caller folds into [blurAvailable].
 */
data class FolderBackdrop(val dim: Float, val tinted: Boolean, val blurDp: Float) {
    companion object {
        fun of(style: LauncherStyle, dark: Boolean, blurAvailable: Boolean): FolderBackdrop = when (style) {
            // Minimal stays flat: a plain dim and never a blur.
            LauncherStyle.MINIMAL -> FolderBackdrop(dim = if (dark) 0.6f else 0.45f, tinted = false, blurDp = 0f)
            // Material 3's scrim; with blur on, a light Pixel-like blur and a lighter scrim.
            LauncherStyle.ANDROID -> if (blurAvailable) FolderBackdrop(0.24f, false, 16f) else FolderBackdrop(0.32f, false, 0f)
            // Glass is about seeing through: mostly blur, little dim.
            LauncherStyle.GLASS -> if (blurAvailable) FolderBackdrop(0.16f, false, 24f) else FolderBackdrop(0.36f, false, 0f)
            LauncherStyle.VIVID -> if (blurAvailable) FolderBackdrop(0.55f, true, 20f) else FolderBackdrop(0.75f, true, 0f)
        }
    }
}
