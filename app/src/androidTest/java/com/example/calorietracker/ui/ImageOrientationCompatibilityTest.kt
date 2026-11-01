package com.example.calorietracker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.util.BitmapUtils
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ImageOrientationCompatibilityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val directory = File(context.cacheDir, "images/lint-exif-regression").apply { mkdirs() }

    private fun image(orientation: Int): File {
        val file = File(directory, "orientation-$orientation.jpg")
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        Canvas(bitmap).drawRect(40f, 0f, 80f, 40f, Paint().apply { color = Color.GREEN })
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        bitmap.recycle()
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file
    }

    private fun verify(file: File, width: Int, height: Int, firstRed: Boolean) {
        val decoded = listOf(
            "path" to BitmapUtils.decodeSampledFromPath(file.absolutePath, 512),
            "file URI" to BitmapUtils.decodeSampledFromUri(context.contentResolver, Uri.fromFile(file), 512),
            "content URI" to BitmapUtils.decodeSampledFromUri(context.contentResolver,
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file), 512)
        )
        decoded.forEach { (route, bitmap) ->
            assertNotNull("$route decoding ${file.name}", bitmap)
            bitmap!!
            try {
                assertEquals(width, bitmap.width)
                assertEquals(height, bitmap.height)
                val first = bitmap.getPixel(width / 4, height / 4)
                val last = bitmap.getPixel(width * 3 / 4, height * 3 / 4)
                assertTrue(if (firstRed) Color.red(first) > 200 && Color.green(first) < 30
                    else Color.green(first) > 200 && Color.red(first) < 30)
                assertTrue(if (firstRed) Color.green(last) > 200 && Color.red(last) < 30
                    else Color.red(last) > 200 && Color.green(last) < 30)
            } finally { bitmap.recycle() }
        }
    }

    @Test fun ordinaryRotationAndMirroringRemainCorrect() {
        verify(image(ExifInterface.ORIENTATION_NORMAL), 80, 40, true)
        verify(image(ExifInterface.ORIENTATION_ROTATE_90), 40, 80, true)
        verify(image(ExifInterface.ORIENTATION_FLIP_HORIZONTAL), 80, 40, false)
    }

    @Test fun validJpegWithExtraMarkerPaddingKeepsRotation() {
        val original = image(ExifInterface.ORIENTATION_ROTATE_90).readBytes()
        assertEquals(0xff, original[2].toInt() and 0xff)
        val padded = File(directory, "permitted-marker-padding.jpg")
        padded.writeBytes(original.copyOfRange(0, 2) + byteArrayOf(0xff.toByte()) + original.copyOfRange(2, original.size))
        verify(padded, 40, 80, true)
    }
}
