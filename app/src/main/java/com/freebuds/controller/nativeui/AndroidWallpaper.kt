package com.freebuds.controller.nativeui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream

internal class AndroidWallpaper(private val activity: Activity) {
    companion object {
        const val REQUEST_CODE = 504
        private const val MAX_EDGE = 1600
    }

    fun choose() {
        activity.startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            },
            REQUEST_CODE,
        )
    }

    fun accept(data: Intent?): String? {
        val uri = data?.data ?: return null
        activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return uri.toString()
    }

    fun read(value: String): ByteArray? {
        val uri = Uri.parse(value)
        if (uri.scheme != "content" && uri.scheme != "file") return null
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options()
        var sample = 1
        val edge = maxOf(bounds.outWidth, bounds.outHeight)
        while (edge / sample > MAX_EDGE) sample *= 2
        options.inSampleSize = sample
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        return try {
            ByteArrayOutputStream().use { output ->
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) output.toByteArray() else null
            }
        } finally {
            bitmap.recycle()
        }
    }
}
