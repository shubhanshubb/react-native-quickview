package com.quickview

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.os.Build
import androidx.core.graphics.drawable.toDrawable
import android.content.res.Resources
import java.io.File
import java.io.IOException

/** Decodes at a reduced size, so a huge photo can't run the app out of memory. */
object Images {
  fun drawable(resources: Resources, file: File, maxSide: Int): Drawable =
    if (Build.VERSION.SDK_INT >= 28) {
      ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height, maxSide))
      }
    } else {
      legacyBitmap(file, maxSide).toDrawable(resources)
    }

  fun bitmap(file: File, maxSide: Int): Bitmap =
    if (Build.VERSION.SDK_INT >= 28) {
      ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height, maxSide))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }
    } else {
      legacyBitmap(file, maxSide)
    }

  fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
    var sample = 1
    while (maxOf(width, height) / sample > maxSide) sample *= 2
    return sample
  }

  private fun legacyBitmap(file: File, maxSide: Int): Bitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    options.inSampleSize = sampleSize(options.outWidth, options.outHeight, maxSide)
    options.inJustDecodeBounds = false
    val bitmap = BitmapFactory.decodeFile(file.path, options)
      ?: throw IOException("Not a readable image")
    val degrees = when (
      ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)
    ) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> return bitmap
    }
    return Bitmap.createBitmap(
      bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
    )
  }
}
