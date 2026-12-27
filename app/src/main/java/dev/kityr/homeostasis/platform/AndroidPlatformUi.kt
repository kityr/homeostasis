package dev.kityr.homeostasis.platform

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController

class AndroidPlatformUi(private val activity: ComponentActivity) : PlatformUi {
    private var pendingHealth: ((Set<String>) -> Unit)? = null
    private var pendingOpen: ((Uri?) -> Unit)? = null
    private var pendingCreate: ((Uri?) -> Unit)? = null
    private var pendingImage: ((Uri?) -> Unit)? = null

    private val healthLauncher = activity.registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val callback = pendingHealth
        pendingHealth = null
        callback?.invoke(granted)
    }

    private val openLauncher = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val callback = pendingOpen
        pendingOpen = null
        callback?.invoke(uri)
    }

    private val createZipLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val callback = pendingCreate
        pendingCreate = null
        callback?.invoke(uri)
    }

    private val createJsonLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val callback = pendingCreate
        pendingCreate = null
        callback?.invoke(uri)
    }

    private val imageLauncher = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val callback = pendingImage
        pendingImage = null
        callback?.invoke(uri)
    }

    override fun requestHealthPermissions(
        permissions: Set<String>,
        onResult: (Set<String>) -> Unit,
    ): Boolean {
        if (pendingHealth != null) return false
        pendingHealth = onResult
        return try {
            healthLauncher.launch(permissions)
            true
        } catch (_: Throwable) {
            pendingHealth = null
            false
        }
    }

    override fun openDocument(mimeTypes: Array<String>, onResult: (Uri?) -> Unit): Boolean {
        if (pendingOpen != null) return false
        pendingOpen = onResult
        return try {
            openLauncher.launch(mimeTypes)
            true
        } catch (_: Throwable) {
            pendingOpen = null
            false
        }
    }

    override fun createDocument(
        mimeType: String,
        suggestedName: String,
        onResult: (Uri?) -> Unit,
    ): Boolean {
        if (pendingCreate != null) return false
        pendingCreate = onResult
        return try {
            if (mimeType == "application/json") {
                createJsonLauncher.launch(suggestedName)
            } else {
                createZipLauncher.launch(suggestedName)
            }
            true
        } catch (_: Throwable) {
            pendingCreate = null
            false
        }
    }

    override fun pickImage(onResult: (Uri?) -> Unit): Boolean {
        if (pendingImage != null) return false
        pendingImage = onResult
        return try {
            imageLauncher.launch(arrayOf("image/*"))
            true
        } catch (_: Throwable) {
            pendingImage = null
            false
        }
    }
}
