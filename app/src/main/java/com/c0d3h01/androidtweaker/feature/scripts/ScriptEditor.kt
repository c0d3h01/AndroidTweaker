package com.c0d3h01.androidtweaker.feature.scripts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.components.page.LocalDock
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_WIDTH
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** The text of a script on the whole page. It keeps what was typed when the screen turns or Android ends the app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScriptEditor(name: String, text: String, onClose: () -> Unit, onSave: (String) -> Unit) {
  val paint = LocalPaint.current
  // At the start, where the script says what it is.
  val field = rememberTextFieldState(text, TextRange.Zero)
  val changed by remember(text) { derivedStateOf { !field.text.contentEquals(text) } }
  val line by remember { derivedStateOf { field.text.subSequence(0, field.selection.end).count { it == '\n' } + 1 } }
  var leaving by remember { mutableStateOf(false) }
  val leave = { if (changed) leaving = true else onClose() }
  BackHandler(onBack = leave)
  Box(Modifier.fillMaxSize().background(paint.page).statusBarsPadding().padding(bottom = LocalDock.current.height), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = PAGE_WIDTH).fillMaxSize()) {
      Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Left, stringResource(R.string.action_back), onClick = leave)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
          Text(name, Modifier.semantics { heading() }, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(stringResource(R.string.script_line, line), style = Type.label, color = paint.ink2, maxLines = 1)
        }
        RoundButton(Icons.Undo, stringResource(R.string.script_undo_typing), enabled = field.undoState.canUndo) { field.undoState.undo() }
        WordButton(stringResource(R.string.script_save), enabled = changed) { onSave(field.text.toString()) }
      }
      val label = stringResource(R.string.script_text)
      BasicTextField(
        field, Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = label },
        textStyle = Type.code.copy(color = paint.ink), cursorBrush = SolidColor(paint.mode.text), lineLimits = TextFieldLineLimits.MultiLine(),
        // Corrections would change commands.
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false),
        decorator = { inner ->
          Box(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp).clip(petal(24.dp, 7.dp)).background(paint.soft).padding(horizontal = 14.dp, vertical = 12.dp)) { inner() }
        },
      )
    }
  }
  if (leaving) Ask(stringResource(R.string.script_discard_title), stringResource(R.string.script_discard_body), { leaving = false }) { close ->
    PetalButton(stringResource(R.string.script_keep_editing), weight = Weight.QUIET, height = 50.dp) { close {} }
    PetalButton(stringResource(R.string.script_discard), weight = Weight.SOLID_DANGER, height = 50.dp) { close(onClose) }
  }
}
