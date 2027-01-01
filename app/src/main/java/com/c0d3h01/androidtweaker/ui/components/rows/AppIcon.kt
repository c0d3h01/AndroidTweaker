package com.c0d3h01.androidtweaker.ui.components.rows

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The icon of an app, or the first letter of its [label] until it is there. */
@Composable
fun AppIcon(packageName: String, label: String, size: Dp = 30.dp, load: (String) -> Drawable?) {
  val bitmap by produceState<ImageBitmap?>(null, packageName) {
    value = withContext(Dispatchers.IO) { runCatching { load(packageName)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
  }
  val paint = LocalPaint.current
  bitmap?.let { Image(it, null, Modifier.size(size).clip(CircleShape)) } ?: Box(
    Modifier.size(size).background(listOf(paint.battery, paint.balanced, paint.performance, paint.gaming)[packageName.hashCode().mod(4)].text, CircleShape),
    contentAlignment = Alignment.Center,
  ) { Text(label.take(1).uppercase(), style = Type.strong, color = paint.onInk) }
}
