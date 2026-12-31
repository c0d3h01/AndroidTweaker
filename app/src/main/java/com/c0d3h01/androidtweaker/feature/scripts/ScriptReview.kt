package com.c0d3h01.androidtweaker.feature.scripts

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.text.body
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

private const val MOST_FILES = 12

/** The risks with their lines, and the kernel files. */
@Composable
internal fun Finds(review: ScriptReview) = Section(stringResource(R.string.script_finds)) {
  review.program?.let { Foot(stringResource(R.string.script_program, it)) }
  Risks(review)
  if (review.files.isNotEmpty()) {
    val more = review.files.size - MOST_FILES
    Foot(stringResource(R.string.script_files))
    review.files.take(MOST_FILES).forEach { Text(it, Modifier.padding(vertical = 3.dp), style = Type.code) }
    if (more > 0) Foot(pluralStringResource(R.plurals.script_files_more, more, more))
  }
}

@Composable
private fun Risks(review: ScriptReview) {
  if (review.risks.isEmpty()) Foot(stringResource(R.string.script_finds_none), Modifier.padding(bottom = 6.dp))
  review.risks.forEach { (risk, line) ->
    InfoRow(stringResource(risk.label), stringResource(R.string.script_line, line), description = stringResource(risk.body), color = LocalPaint.current.bad)
  }
}

/** One line of a script, with its number. */
@Composable
internal fun CodeLine(number: Int, line: String, count: Int) {
  val paint = LocalPaint.current
  val wide = (count.toString().length * 8 + 12) * LocalDensity.current.fontScale
  Row(Modifier.fillMaxWidth()) {
    Text("$number", Modifier.width(wide.dp).padding(end = 12.dp).clearAndSetSemantics {}, style = Type.code, color = paint.ink3, textAlign = TextAlign.End, maxLines = 1)
    Text(line, Modifier.weight(1f), style = Type.code, color = if (line.trimStart().startsWith("#")) paint.ink2 else paint.ink)
  }
}
