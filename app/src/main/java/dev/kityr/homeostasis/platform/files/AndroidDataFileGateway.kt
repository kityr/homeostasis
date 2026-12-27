package dev.kityr.homeostasis.platform.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.kityr.homeostasis.platform.PlatformUi
import dev.kityr.homeostasis.ui.state.DataFileGateway
import dev.kityr.homeostasis.ui.state.DataFileKind
import dev.kityr.homeostasis.ui.state.DataReadResult
import dev.kityr.homeostasis.ui.state.DataWriteResult
import dev.kityr.homeostasis.ui.state.ImagePickResult
import dev.kityr.homeostasis.ui.state.ImagePickerGateway
import dev.kityr.homeostasis.platform.ai.AiImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidDataFileGateway(
    context: Context,
    private val scope: CoroutineScope,
    private val uiProvider: () -> PlatformUi?,
) : DataFileGateway {
    private val appContext = context.applicationContext

    override fun read(kind: DataFileKind, onResult: (DataReadResult) -> Unit) {
        val ui = uiProvider()
        if (ui == null) {
            onResult(DataReadResult.Error("file picker unavailable"))
            return
        }
        val types = when (kind) {
            DataFileKind.ZERO_ZIP -> arrayOf(
                "application/zip",
                "application/x-zip-compressed",
                "application/octet-stream",
            )
            DataFileKind.JSON_BACKUP -> arrayOf(
                "application/json",
                "text/plain",
                "application/octet-stream",
            )
        }
        val launched = ui.openDocument(types) { uri ->
            if (uri == null) {
                onResult(DataReadResult.Cancelled)
                return@openDocument
            }
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    readUri(uri, kind)
                }
                onResult(result)
            }
        }
        if (!launched) {
            onResult(DataReadResult.Error("file picker unavailable"))
        }
    }

    private fun readUri(uri: Uri, kind: DataFileKind): DataReadResult {
        return try {
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null) {
                DataReadResult.Error("could not read selected file")
            } else {
                val name = displayName(uri) ?: kind.defaultName
                DataReadResult.Data(name, bytes)
            }
        } catch (_: Throwable) {
            DataReadResult.Error("could not read selected file")
        }
    }

    override fun write(
        kind: DataFileKind,
        suggestedName: String,
        bytes: ByteArray,
        onResult: (DataWriteResult) -> Unit,
    ) {
        val ui = uiProvider()
        if (ui == null) {
            onResult(DataWriteResult.Error("file picker unavailable"))
            return
        }
        val mime = when (kind) {
            DataFileKind.ZERO_ZIP -> "application/zip"
            DataFileKind.JSON_BACKUP -> "application/json"
        }
        val launched = ui.createDocument(mime, suggestedName) { uri ->
            if (uri == null) {
                onResult(DataWriteResult.Cancelled)
                return@createDocument
            }
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    try {
                        val stream = appContext.contentResolver.openOutputStream(uri, "wt")
                        if (stream == null) {
                            DataWriteResult.Error("")
                        } else {
                            stream.use {
                                it.write(bytes)
                                it.flush()
                            }
                            DataWriteResult.Saved
                        }
                    } catch (_: Throwable) {
                        DataWriteResult.Error("")
                    }
                }
                onResult(result)
            }
        }
        if (!launched) {
            onResult(DataWriteResult.Error("file picker unavailable"))
        }
    }

    private fun displayName(uri: Uri): String? {
        try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
    }
}

class AndroidImagePickerGateway(
    context: Context,
    private val scope: CoroutineScope,
    private val uiProvider: () -> PlatformUi?,
) : ImagePickerGateway {
    private val appContext = context.applicationContext

    override fun pick(onResult: (ImagePickResult) -> Unit) {
        val ui = uiProvider()
        if (ui == null) {
            onResult(ImagePickResult.Error("image picker unavailable"))
            return
        }
        val launched = ui.pickImage { uri ->
            if (uri == null) {
                onResult(ImagePickResult.Cancelled)
                return@pickImage
            }
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    val dataUrl = AiImage.inputToDataUrl(appContext, uri.toString())
                    if (dataUrl == null) {
                        ImagePickResult.Error("could not read image")
                    } else {
                        val name = displayName(uri) ?: "image.jpg"
                        ImagePickResult.Picked(name, dataUrl)
                    }
                }
                onResult(result)
            }
        }
        if (!launched) {
            onResult(ImagePickResult.Error("image picker unavailable"))
        }
    }

    private fun displayName(uri: Uri): String? {
        try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }
    }
}
