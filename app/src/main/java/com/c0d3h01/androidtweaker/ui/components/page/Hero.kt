package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import com.c0d3h01.androidtweaker.ui.theme.upTo

/** The top of a page: a small flower with [words] beside it. */
@Composable
fun Hero(flower: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier, size: Dp = if (LocalConfiguration.current.screenWidthDp < 375) 116.dp else 132.dp, words: @Composable ColumnScope.() -> Unit) = Row(
  modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
  flower(Modifier.offset(x = (-6).dp).width(size))
  Column(Modifier.weight(1f), content = words)
}

/** A percent with what it means. A tap on it opens more when there is an [onClick]. */
@Composable
fun Percent(percent: Int?, title: String, text: String?, onClick: (() -> Unit)? = null) {
  val paint = LocalPaint.current
  Column(
    (if (onClick == null) Modifier else Modifier.press(petal(20.dp, 6.dp), shrink = 0.97f, onClick = onClick)).fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 4.dp),
  ) {
    Text(
      buildAnnotatedString {
        val digits = percent?.toString() ?: "—"
        append(digits.dropLast(1))
        // A hair of room before the sign, without a space that a screen reader would meet.
        withStyle(SpanStyle(letterSpacing = 0.05.em)) { append(digits.takeLast(1)) }
        if (percent != null) withStyle(
          SpanStyle(fontSize = Type.level.fontSize * 0.55f, fontWeight = FontWeight.Bold, color = paint.mode.fill, letterSpacing = 0.em, baselineShift = BaselineShift(0.5f)),
        ) { append("%") }
      },
      Modifier.padding(bottom = 3.dp), style = Type.level.upTo(1.3f),
    )
    Text(title, style = Type.strong)
    if (text != null) Text(text, style = Type.value, color = paint.ink2)
  }
}
