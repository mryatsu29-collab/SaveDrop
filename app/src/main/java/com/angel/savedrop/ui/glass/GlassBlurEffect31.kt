package com.angel.savedrop.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/** Native blur fallback for Android 12 and for devices whose AGSL driver rejects the custom shader. */
@RequiresApi(Build.VERSION_CODES.S)
internal fun createNativeBlurEffect31(radiusPx: Float): RenderEffect =
    AndroidRenderEffect.createBlurEffect(
        radiusPx,
        radiusPx,
        Shader.TileMode.CLAMP,
    ).asComposeRenderEffect()
