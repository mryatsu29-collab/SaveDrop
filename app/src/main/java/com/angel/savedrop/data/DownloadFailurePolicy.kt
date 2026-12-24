package com.angel.savedrop.data

import java.io.IOException

internal class DownloadHttpException(val status: Int) :
    IOException("No se pudo descargar el archivo (HTTP $status).")

internal class DownloadStorageException(cause: Exception) :
    IllegalStateException("No se pudo escribir el archivo. Comprueba el espacio disponible y los permisos.", cause)

internal fun shouldRetryDownload(error: Exception): Boolean = when (error) {
    is DownloadHttpException -> error.status == 408 || error.status == 429 || error.status in 500..599
    is DownloadStorageException -> false
    else -> error is IOException
}
