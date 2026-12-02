package com.c0d3h01.androidtweaker.core.common

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Writes a cache file and opens the system share sheet. Nothing is uploaded by the app. */
object Sharing {
  fun shareText(context: Context, name: String, mime: String, content: String, title: String) {
    val file = File(context.cacheDir, name).apply { writeText(content) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
      .setType(mime)
      .putExtra(Intent.EXTRA_STREAM, uri)
      .putExtra(Intent.EXTRA_SUBJECT, title)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}
