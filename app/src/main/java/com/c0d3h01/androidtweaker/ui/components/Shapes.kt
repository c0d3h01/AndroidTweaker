package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * Material 3 Expressive shapes used for icon containers. Each kind of content keeps
 * its own silhouette so screens never collapse into rows of identical rounded squares.
 */
object Silhouette {
  val Cookie: RoundedPolygon get() = MaterialShapes.Cookie9Sided
  val Cookie4: RoundedPolygon get() = MaterialShapes.Cookie4Sided
  val Cookie12: RoundedPolygon get() = MaterialShapes.Cookie12Sided
  val VerySunny: RoundedPolygon get() = MaterialShapes.VerySunny
  val Flower: RoundedPolygon get() = MaterialShapes.Flower
  val Heart: RoundedPolygon get() = MaterialShapes.Heart
  val Clover: RoundedPolygon get() = MaterialShapes.Clover4Leaf
  val Sunny: RoundedPolygon get() = MaterialShapes.Sunny
  val SoftBurst: RoundedPolygon get() = MaterialShapes.SoftBurst
  val Pill: RoundedPolygon get() = MaterialShapes.Pill
  val Gem: RoundedPolygon get() = MaterialShapes.Gem
  val Diamond: RoundedPolygon get() = MaterialShapes.PuffyDiamond
  val Arch: RoundedPolygon get() = MaterialShapes.Arch
  val Circle: RoundedPolygon get() = MaterialShapes.Circle
  val Square: RoundedPolygon get() = MaterialShapes.Square
}

/** Scales a list of cubics into [size], keeping the outline centred. */
private fun cubicsToPath(cubics: List<Cubic>, bounds: FloatArray, size: Size): Path {
  val width = (bounds[2] - bounds[0]).takeIf { it > 0f } ?: 1f
  val height = (bounds[3] - bounds[1]).takeIf { it > 0f } ?: 1f
  val sx = size.width / width
  val sy = size.height / height
  val path = Path()
  cubics.forEachIndexed { index, c ->
    if (index == 0) path.moveTo((c.anchor0X - bounds[0]) * sx, (c.anchor0Y - bounds[1]) * sy)
    path.cubicTo(
      (c.control0X - bounds[0]) * sx, (c.control0Y - bounds[1]) * sy,
      (c.control1X - bounds[0]) * sx, (c.control1Y - bounds[1]) * sy,
      (c.anchor1X - bounds[0]) * sx, (c.anchor1Y - bounds[1]) * sy,
    )
  }
  path.close()
  return path
}

/** A [RoundedPolygon] as a Compose [Shape], stretched to the element's bounds. */
class PolygonShape(private val polygon: RoundedPolygon) : Shape {
  private val bounds = polygon.calculateBounds()
  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
    Outline.Generic(cubicsToPath(polygon.cubics, bounds, size))
}

/** An in-between outline of two polygons; [progress] 0 is [from], 1 is [to]. */
class MorphShape(private val morph: Morph, private val progress: Float, private val bounds: FloatArray) : Shape {
  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
    Outline.Generic(cubicsToPath(morph.asCubics(progress), bounds, size))
}

/** Shared bounds for both ends of a morph so the outline never jumps in size. */
private fun unionBounds(a: RoundedPolygon, b: RoundedPolygon): FloatArray {
  val x = a.calculateBounds()
  val y = b.calculateBounds()
  return floatArrayOf(minOf(x[0], y[0]), minOf(x[1], y[1]), maxOf(x[2], y[2]), maxOf(x[3], y[3]))
}

/**
 * Morphs between [from] and [to] with a spatial spring whenever [atEnd] flips, so a
 * state change reads as the shape itself transforming rather than a cross-fade.
 */
@Composable
fun rememberMorphShape(from: RoundedPolygon, to: RoundedPolygon, atEnd: Boolean): Shape {
  val morph = remember(from, to) { Morph(from, to) }
  val bounds = remember(from, to) { unionBounds(from, to) }
  val progress by animateFloatAsState(if (atEnd) 1f else 0f, Motion.spatialSlow(), label = "morph")
  return remember(morph, bounds, progress) { MorphShape(morph, progress, bounds) }
}

@Composable
fun rememberPolygonShape(polygon: RoundedPolygon): Shape = remember(polygon) { PolygonShape(polygon) }

/** An icon inside an expressive silhouette. */
@Composable
fun ShapedIcon(
  icon: ImageVector,
  modifier: Modifier = Modifier,
  shape: RoundedPolygon = Silhouette.Cookie,
  container: Color = MaterialTheme.colorScheme.secondaryContainer,
  content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  size: Dp = 40.dp,
  iconSize: Dp = size * 0.5f,
) {
  Box(
    modifier.size(size).clip(rememberPolygonShape(shape)).background(container),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, null, tint = content, modifier = Modifier.size(iconSize))
  }
}

/**
 * Indeterminate work indicator. Uses Material 3 Expressive's morphing loading
 * indicator instead of a spinner; [size] keeps it inside the icon slot it replaces.
 */
@Composable
fun BusyIndicator(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, size: Dp = 24.dp) {
  LoadingIndicator(modifier = modifier.size(size), color = color)
}
