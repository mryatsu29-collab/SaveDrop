package com.angel.savedrop.environment

import android.content.Context
import androidx.compose.runtime.Composable
import com.angel.savedrop.sandbox.SandboxStore

@Composable fun VariantHost(viewModel: com.angel.savedrop.ui.SaveDropViewModel, content: @Composable () -> Unit) = com.angel.savedrop.sandbox.ProductHost(viewModel)

object VariantAccess {
    // Does not match the official app's historical "Download/SaveDrop%" import query.
    const val downloadDirectory = "Sandbox SaveDrop"
    const val historyPathPattern = "Download/Sandbox SaveDrop/%"
    fun admit(context: Context, audio: Boolean, request: String): String? = SandboxStore.get(context).admit(audio, request)
    fun refund(context: Context, request: String) = SandboxStore.get(context).refund(request)
    fun queued(context: Context, id: String, base: String, title: String, source: String) = com.angel.savedrop.sandbox.TransferCenter.queued(context, id, base, title, source)
    fun progress(base: String, bytes: Long, total: Long?) = com.angel.savedrop.sandbox.TransferCenter.progress(base, bytes, total)
    suspend fun awaitTransfer(base: String) = com.angel.savedrop.sandbox.TransferCenter.awaitTransfer(base)
}
