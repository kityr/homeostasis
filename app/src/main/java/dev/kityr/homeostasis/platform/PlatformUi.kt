package dev.kityr.homeostasis.platform

import android.net.Uri

interface PlatformUi {
    fun requestHealthPermissions(
        permissions: Set<String>,
        onResult: (Set<String>) -> Unit,
    ): Boolean

    fun openDocument(mimeTypes: Array<String>, onResult: (Uri?) -> Unit): Boolean

    fun createDocument(
        mimeType: String,
        suggestedName: String,
        onResult: (Uri?) -> Unit,
    ): Boolean

    fun pickImage(onResult: (Uri?) -> Unit): Boolean
}
