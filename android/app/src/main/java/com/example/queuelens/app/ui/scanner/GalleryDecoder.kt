package com.example.queuelens.app.ui.scanner

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface

internal fun gallerySampleSize(width: Int, height: Int): Int {
    require(width > 0 && height > 0)
    var sample = 1
    while (maxOf(width, height) > 2048L * sample) sample *= 2
    return sample
}

internal fun decodeGalleryImage(resolver: ContentResolver, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder applies EXIF rotation and mirroring, including for sampled images.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setTargetSampleSize(gallerySampleSize(info.size.width, info.size.height))
            decoder.setOnPartialImageListener { false }
        }
    }

    fun stream() = requireNotNull(resolver.openInputStream(uri))
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it, null, options) }
    options.inSampleSize = gallerySampleSize(options.outWidth, options.outHeight)
    options.inJustDecodeBounds = false
    val exif = stream().use { ExifInterface(it) }
    val bitmap = requireNotNull(stream().use { BitmapFactory.decodeStream(it, null, options) })
    val transform = Matrix().apply {
        if (exif.isFlipped) postScale(-1f, 1f)
        postRotate(exif.rotationDegrees.toFloat())
    }
    if (transform.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
        .also { if (it !== bitmap) bitmap.recycle() }
}
