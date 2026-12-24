package com.angel.savedrop.environment

import android.content.Context
import androidx.compose.runtime.Composable

@Composable fun VariantHost(viewModel: com.angel.savedrop.ui.SaveDropViewModel, content: @Composable () -> Unit) = content()

object VariantAccess {
    const val downloadDirectory = "SaveDrop"
    const val historyPathPattern = "Download/SaveDrop%"
    fun admit(context: Context, audio: Boolean, request: String): String? = null
    fun refund(context: Context, request: String) = Unit
    fun queued(context: Context, id: String, base: String, title: String, source: String) = Unit
    fun progress(base: String, bytes: Long, total: Long?) = Unit
    suspend fun awaitTransfer(base: String) = Unit
}
