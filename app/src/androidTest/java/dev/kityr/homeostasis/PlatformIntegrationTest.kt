package dev.kityr.homeostasis

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import dev.kityr.homeostasis.platform.PlatformUi
import dev.kityr.homeostasis.platform.ai.AiImage
import dev.kityr.homeostasis.platform.files.AndroidDataFileGateway
import dev.kityr.homeostasis.platform.health.AndroidHealthService
import dev.kityr.homeostasis.ui.state.DataFileKind
import dev.kityr.homeostasis.ui.state.DataReadResult
import dev.kityr.homeostasis.ui.state.DataWriteResult
import dev.kityr.homeostasis.ui.state.HealthPermissionStatus
import java.io.File
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Test

class PlatformIntegrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun launchThemeUsesDarkBackgroundAndSplash() {
        val theme = context.resources.newTheme()
        theme.applyStyle(R.style.Theme_Homeostasis, true)
        val expected = Color.rgb(0x0F, 0x0F, 0x0E)

        val bgAttrs = theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
        val windowBackground = bgAttrs.getColor(0, 0)
        bgAttrs.recycle()
        assertEquals(expected, windowBackground)

        if (Build.VERSION.SDK_INT >= 31) {
            val splashAttrs = theme.obtainStyledAttributes(
                intArrayOf(android.R.attr.windowSplashScreenBackground),
            )
            val splashBackground = splashAttrs.getColor(0, 0)
            splashAttrs.recycle()
            assertEquals(expected, splashBackground)
        }
    }

    @Test
    fun aiImageDownscalesAndEncodesJpegDataUrl() {
        val source = Bitmap.createBitmap(2048, 1024, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(120, 180, 90))
        val url = AiImage.bitmapToDataUrl(source)
        assertNotNull(url)
        source.recycle()
        assertTrue(url!!.startsWith(AiImage.DATA_URL_PREFIX))
        val bytes = Base64.getDecoder().decode(url.removePrefix(AiImage.DATA_URL_PREFIX))
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(decoded)
        assertEquals(1024, decoded.width)
        assertEquals(512, decoded.height)
        decoded!!.recycle()
    }

    @Test
    fun aiImageReadsFileAndDownscalesToMax() {
        val source = Bitmap.createBitmap(1200, 2400, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(200, 100, 50))
        val file = File(context.cacheDir, "ai-image-test.png")
        java.io.FileOutputStream(file).use { out ->
            source.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        source.recycle()
        try {
            val url = AiImage.inputToDataUrl(context, file.absolutePath)
            assertNotNull(url)
            assertTrue(url!!.startsWith(AiImage.DATA_URL_PREFIX))
            val bytes = Base64.getDecoder().decode(url.removePrefix(AiImage.DATA_URL_PREFIX))
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertNotNull(decoded)
            assertTrue(decoded!!.width <= 1024 && decoded.height <= 1024)
            assertEquals(512, decoded.width)
            assertEquals(1024, decoded.height)
            decoded.recycle()
        } finally {
            file.delete()
        }
    }

    @Test
    fun dataFileGatewayUsesSafContractsAndHandlesCancel() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var openTypes: Array<String>? = null
        var createMime: String? = null
        var createName: String? = null
        val ui = object : PlatformUi {
            override fun requestHealthPermissions(
                permissions: Set<String>,
                onResult: (Set<String>) -> Unit,
            ): Boolean = false

            override fun openDocument(
                mimeTypes: Array<String>,
                onResult: (Uri?) -> Unit,
            ): Boolean {
                openTypes = mimeTypes
                onResult(null)
                return true
            }

            override fun createDocument(
                mimeType: String,
                suggestedName: String,
                onResult: (Uri?) -> Unit,
            ): Boolean {
                createMime = mimeType
                createName = suggestedName
                onResult(null)
                return true
            }

            override fun pickImage(onResult: (Uri?) -> Unit): Boolean {
                onResult(null)
                return true
            }
        }
        val gateway = AndroidDataFileGateway(context, scope) { ui }
        var readResult: DataReadResult? = null
        val readLatch = CountDownLatch(1)
        gateway.read(DataFileKind.ZERO_ZIP) {
            readResult = it
            readLatch.countDown()
        }
        assertTrue(readLatch.await(5, TimeUnit.SECONDS))
        assertEquals(DataReadResult.Cancelled, readResult)
        assertTrue(openTypes?.contains("application/zip") == true)

        var writeResult: DataWriteResult? = null
        gateway.write(DataFileKind.JSON_BACKUP, "homeostasis-backup.json", byteArrayOf(1, 2, 3)) {
            writeResult = it
        }
        assertEquals(DataWriteResult.Cancelled, writeResult)
        assertEquals("application/json", createMime)
        assertEquals("homeostasis-backup.json", createName)
        scope.cancel()
    }

    @Test
    fun healthServiceReportsStatusWithoutCrashing() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val service = AndroidHealthService(context, scope) { null }
        val status = service.permissionStatus()
        assertTrue(
            status == HealthPermissionStatus.UNAVAILABLE ||
                status == HealthPermissionStatus.DENIED ||
                status == HealthPermissionStatus.GRANTED,
        )
        assertEquals(HealthPermissionStatus.UNAVAILABLE, service.requestPermission())
        assertTrue(service.activeCalories().isEmpty())
        scope.cancel()
    }
}
