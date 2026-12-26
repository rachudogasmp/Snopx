package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import com.example.data.PerformanceProfile
import java.io.ByteArrayOutputStream

/**
 * Converts CameraX ImageProxy YUV_420_888 frames directly into compact rotated JPEG bytes
 * sized for the selected low-end PerformanceProfile.
 */
object CameraFrameEncoder {

    fun encodeToJpeg(
        image: ImageProxy,
        profile: PerformanceProfile,
        mirrorHorizontal: Boolean
    ): ByteArray? {
        return try {
            val nv21 = yuv420888ToNv21(image)
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val rawOut = ByteArrayOutputStream(24 * 1024)
            yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 72, rawOut)
            val rawBytes = rawOut.toByteArray()

            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null

            val matrix = Matrix().apply {
                postRotate(image.imageInfo.rotationDegrees.toFloat())
                if (mirrorHorizontal) {
                    postScale(-1f, 1f)
                }
            }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()

            val targetW = if (rotated.width >= rotated.height) profile.videoWidth else profile.videoHeight
            val targetH = if (rotated.width >= rotated.height) profile.videoHeight else profile.videoWidth
            val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
            if (scaled !== rotated) rotated.recycle()

            val finalOut = ByteArrayOutputStream(16 * 1024)
            scaled.compress(Bitmap.CompressFormat.JPEG, profile.videoJpegQuality, finalOut)
            scaled.recycle()
            finalOut.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun yuv420888ToNv21(image: ImageProxy): ByteArray {
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)
        return nv21
    }
}
