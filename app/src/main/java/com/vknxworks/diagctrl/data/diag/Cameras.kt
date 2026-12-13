package com.vknxworks.diagctrl.data.diag

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.math.sqrt

/** One camera as Android lists it. */
data class Cam(
    val id: String,
    /** Set for a lens inside a multi-camera that's opened through [id] (the "logical" camera). */
    val physicalId: String?,
    val facing: Int?,
    val pixels: Size?,
    /** False when the phone only tells apps a reduced (binned) size, so [pixels] may be below the spec sheet. */
    val fullSize: Boolean,
    val focalMm: Float?,
    val flash: Boolean,
    val ois: Boolean,
)

/** What came out of one camera. */
data class Shot(
    val cam: Cam,
    val frames: Int,
    val mean: Double,
    val std: Double,
    /** A small black-and-white picture of what the camera saw, to show on screen (never saved). */
    val preview: Bitmap?,
    val error: Boolean,
) {
    /** Frames arrived, and the picture has some detail in it (a covered or dead sensor gives a flat image). */
    val ok: Boolean get() = !error && frames > 0 && std >= 2.5
    val unclear: Boolean get() = !error && frames > 0 && std < 2.5
}

object CameraProbe {
    fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Every camera an app can open, including the separate lenses of a multi-camera when the phone allows it. */
    fun list(context: Context): List<Cam> {
        val cm = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        val ids = runCatching { cm.cameraIdList.toList() }.getOrDefault(emptyList())
        val out = mutableListOf<Cam>()
        for (id in ids) {
            val c = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            out += describe(id, null, c)
            val physical = runCatching { c.physicalCameraIds }.getOrDefault(emptySet()).filter { it !in ids }
            for (p in physical) {
                val pc = runCatching { cm.getCameraCharacteristics(p) }.getOrNull() ?: continue
                out += describe(id, p, pc)
            }
        }
        return out
    }

    private fun describe(id: String, physical: String?, c: CameraCharacteristics) = Cam(
        id = id,
        physicalId = physical,
        facing = c.get(CameraCharacteristics.LENS_FACING),
        // Quad-Bayer sensors (most 48/50 MP cameras) report their binned size as the normal pixel array,
        // so a 50 MP camera would read as 12.5 MP. The full-resolution array is the one on the box.
        pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION)
            ?: c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE),
        // Some makers (Fairphone, for one) keep the full resolution for their own camera app.
        fullSize = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION) != null,
        focalMm = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull(),
        flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
        ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.any { it != 0 } == true,
    )

    fun label(context: Context, cam: Cam, index: Int): String {
        val side = context.getString(
            when (cam.facing) {
                CameraCharacteristics.LENS_FACING_FRONT -> R.string.cam_front
                CameraCharacteristics.LENS_FACING_BACK -> R.string.cam_back
                else -> R.string.cam_external
            },
        )
        val mp = cam.pixels?.let {
            val size = Fmt.megapixels(it.width, it.height)
            " · " + if (cam.fullSize) size else context.getString(R.string.cam_mp_apps, size)
        } ?: ""
        val focal = cam.focalMm?.let { " · " + Fmt.dec(it.toDouble()) + " mm" } ?: ""
        return "$side ${index + 1}$mp$focal"
    }

    /** Opens [cam], lets exposure settle for a few frames, and looks at the last one. */
    @SuppressLint("MissingPermission")
    suspend fun capture(context: Context, cam: Cam): Shot = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(CameraManager::class.java) ?: return@withContext Shot(cam, 0, 0.0, 0.0, null, true)
        val thread = HandlerThread("diag-camera").apply { start() }
        val handler = Handler(thread.looper)
        val executor = Executor { handler.post(it) }
        var device: CameraDevice? = null
        var reader: ImageReader? = null
        try {
            val chars = cm.getCameraCharacteristics(cam.physicalId ?: cam.id)
            val sizes = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
            // The smallest size of at least 320 × 240: plenty to judge, cheap to read.
            val size = sizes.filter { it.width >= 320 && it.height >= 240 }.minByOrNull { it.width * it.height } ?: sizes.firstOrNull()
                ?: return@withContext Shot(cam, 0, 0.0, 0.0, null, true)
            val r = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 4)
            reader = r
            var frames = 0
            val done = CompletableDeferred<Triple<Double, Double, Bitmap?>>()
            r.setOnImageAvailableListener({ ir ->
                val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    frames++
                    // Auto exposure needs a few frames; use the 12th, or what there is after the timeout.
                    if (frames >= 12 && !done.isCompleted) done.complete(analyse(img))
                } finally {
                    img.close()
                }
            }, handler)
            val opened = CompletableDeferred<CameraDevice?>()
            cm.openCamera(cam.id, executor, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) { if (!opened.complete(camera)) camera.close() }
                override fun onDisconnected(camera: CameraDevice) { camera.close(); opened.complete(null) }
                override fun onError(camera: CameraDevice, error: Int) { camera.close(); opened.complete(null) }
            })
            val dev = withTimeoutOrNull(5_000) { opened.await() }
            if (dev == null) {
                // A camera that opens after we gave up is closed straight away (onOpened above).
                opened.cancel()
                return@withContext Shot(cam, 0, 0.0, 0.0, null, true)
            }
            device = dev
            val output = OutputConfiguration(r.surface).apply { if (cam.physicalId != null) setPhysicalCameraId(cam.physicalId) }
            val session = CompletableDeferred<CameraCaptureSession?>()
            dev.createCaptureSession(
                SessionConfiguration(SessionConfiguration.SESSION_REGULAR, listOf(output), executor, object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) { session.complete(s) }
                    override fun onConfigureFailed(s: CameraCaptureSession) { session.complete(null) }
                }),
            )
            val s = withTimeoutOrNull(5_000) { session.await() } ?: return@withContext Shot(cam, 0, 0.0, 0.0, null, true)
            val request = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(r.surface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }.build()
            s.setRepeatingRequest(request, null, handler)
            val result = withTimeoutOrNull(4_000) { done.await() }
            runCatching { s.stopRepeating() }
            runCatching { s.close() }
            if (result == null) Shot(cam, frames, 0.0, 0.0, null, frames == 0)
            else Shot(cam, frames, result.first, result.second, result.third, false)
        } catch (e: Exception) {
            Shot(cam, 0, 0.0, 0.0, null, true)
        } finally {
            runCatching { device?.close() }
            runCatching { reader?.close() }
            thread.quitSafely()
        }
    }

    /** Mean and spread of the brightness, and a 160-pixel-wide grey picture, from the Y plane. */
    private fun analyse(img: Image): Triple<Double, Double, Bitmap?> {
        val plane = img.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixStride = plane.pixelStride
        val w = img.width
        val h = img.height
        val step = maxOf(1, w / 160)
        val pw = w / step
        val ph = h / step
        val pixels = IntArray(pw * ph)
        var sum = 0.0
        var sq = 0.0
        var n = 0
        for (y in 0 until ph) {
            for (x in 0 until pw) {
                val idx = (y * step) * rowStride + (x * step) * pixStride
                if (idx >= buf.limit()) continue
                val v = buf.get(idx).toInt() and 0xFF
                sum += v
                sq += v.toDouble() * v
                n++
                pixels[y * pw + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        if (n == 0) return Triple(0.0, 0.0, null)
        val mean = sum / n
        val std = sqrt((sq / n - mean * mean).coerceAtLeast(0.0))
        val bmp = runCatching { Bitmap.createBitmap(pixels, pw, ph, Bitmap.Config.ARGB_8888) }.getOrNull()
        return Triple(mean, std, bmp)
    }

    /** Opens every camera in turn. [onShot] gets each picture as it's taken, for the screen. */
    suspend fun run(context: Context, onShot: (Int, Int, Shot) -> Unit = { _, _, _ -> }): TestResult {
        if (!allowed(context)) {
            return TestResult(TestId.CAMERAS, Outcome.SKIPPED, listOf(Detail(context.getString(R.string.v_note), context.getString(R.string.v_needs_camera_permission))))
        }
        val cams = list(context)
        if (cams.isEmpty()) return TestResult(TestId.CAMERAS, Outcome.NOT_PRESENT)
        val d = mutableListOf<Detail>()
        var failed = false
        var unclear = false
        val counts = mutableMapOf<Int?, Int>()
        cams.forEachIndexed { i, cam ->
            val n = counts.getOrDefault(cam.facing, 0)
            counts[cam.facing] = n + 1
            val shot = capture(context, cam)
            onShot(i, cams.size, shot)
            val state = when {
                shot.ok -> R.string.v_ok
                // A lens behind a multi-camera that the phone won't open on its own isn't a fault.
                shot.error && cam.physicalId != null -> R.string.v_not_separately
                shot.error -> R.string.v_wont_open
                else -> R.string.v_too_dark
            }
            if (shot.error && cam.physicalId == null) failed = true
            if (shot.unclear) unclear = true
            d += Detail(label(context, cam, n), context.getString(state) + if (cam.ois) " · OIS" else "")
        }
        val outcome = when {
            failed -> Outcome.FAIL
            unclear -> Outcome.SKIPPED
            else -> Outcome.PASS
        }
        if (unclear) d += Detail(context.getString(R.string.v_note), context.getString(R.string.v_uncover))
        return TestResult(TestId.CAMERAS, outcome, d)
    }

    /** Cameras with a flash, for the flash test. */
    fun flashIds(context: Context): List<String> {
        val cm = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        return runCatching { cm.cameraIdList.filter { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrDefault(emptyList())
    }

    fun torch(context: Context, id: String, on: Boolean): Boolean =
        runCatching { context.getSystemService(CameraManager::class.java)?.setTorchMode(id, on) }.isSuccess
}
