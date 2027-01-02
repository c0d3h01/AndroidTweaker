package com.c0d3h01.androidtweaker.feature.scripts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.text.body
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

private const val MOST_FILES = 3

/** The risks with their lines, and the kernel files. */
@Composable
internal fun Finds(review: ScriptReview) = Section(stringResource(R.string.script_finds)) {
  review.program?.let { Foot(stringResource(R.string.script_program, it)) }
  Risks(review)
  if (review.files.isNotEmpty()) {
    var all by remember(review) { mutableStateOf(false) }
    val more = if (all) 0 else review.files.size - MOST_FILES
    Column(Modifier.rowOut().fillMaxWidth().press(petal(16.dp, 5.dp), more > 0) { all = true }.padding(horizontal = 8.dp, vertical = 6.dp)) {
      Text(stringResource(R.string.script_files), style = Type.row)
      review.files.take(if (all) review.files.size else MOST_FILES).forEach { Text(it, style = Type.code.copy(lineHeight = 17.sp), color = LocalPaint.current.ink2) }
      if (more > 0) Text(pluralStringResource(R.plurals.script_files_more, more, more), style = Type.second, color = LocalPaint.current.ink2)
    }
  }
}

@Composable
private fun Risks(review: ScriptReview) {
  if (review.risks.isEmpty() && review.files.isEmpty()) Foot(stringResource(R.string.script_finds_none))
  review.risks.forEach { (risk, line) ->
    InfoRow(stringResource(risk.label), stringResource(R.string.script_line, line), description = stringResource(risk.body), icon = Icons.Warn, tint = LocalPaint.current.warn)
  }
}

/** One line of a script, with its number, on the ground that all lines share. */
@Composable
internal fun CodeLine(number: Int, line: String, count: Int) {
  val paint = LocalPaint.current
  val wide = maxOf(26, count.toString().length * 8) * LocalDensity.current.fontScale
  val first = number == 1
  val last = number == count
  val end = 8.dp
  Row(
    Modifier.rowOut(6.dp).fillMaxWidth()
      .background(paint.soft, RoundedCornerShape(if (first) 18.dp else 0.dp, if (first) 6.dp else 0.dp, if (last) 18.dp else 0.dp, if (last) 6.dp else 0.dp))
      .padding(start = 6.dp, end = 6.dp, top = if (first) end else 0.dp, bottom = if (last) end else 0.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("$number", Modifier.width(wide.dp).clearAndSetSemantics {}, style = Type.code, color = paint.ink2.copy(alpha = 0.75f), textAlign = TextAlign.End, maxLines = 1)
    Text(line, Modifier.weight(1f), style = Type.code)
  }
}
