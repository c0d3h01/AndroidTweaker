package com.c0d3h01.androidtweaker.feature.scripts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet

/** Before a text that the user didn't agree to yet runs: what it touches. */
@Composable
internal fun QuestionSheet(question: ScriptQuestion, page: ScriptPage, model: ScriptActions, onFix: () -> Unit) {
  val mistake = question.review?.mistake
  val save = question.wish is ScriptWish.Save
  var agreed by remember { mutableStateOf(false) }
  Sheet(
    stringResource(
      when (question.wish) {
        ScriptWish.Run -> R.string.script_ask_run
        is ScriptWish.At -> R.string.script_ask_moment
        is ScriptWish.Save -> R.string.script_ask_save
      },
    ),
    onDismiss = { model.answer(agreed) },
    foot = {
      if (mistake != null) PetalButton(stringResource(R.string.script_ask_fix)) { close(onFix) }
      else PetalButton(stringResource(if (question.wish == ScriptWish.Run) R.string.script_run else if (save) R.string.script_save else R.string.script_ask_allow)) {
        agreed = true
        close()
      }
    },
  ) {
    if (mistake != null) return@Sheet Lead(stringResource(R.string.script_mistake_body, mistake))
    Lead(stringResource(R.string.script_ask_root))
    if (save && page.script.origin == ScriptOrigin.MODE) Lead(stringResource(R.string.script_ask_mode))
    question.review?.let { Finds(it) }
  }
}

@Composable
internal fun RemoveQuestion(page: ScriptPage, onDismiss: () -> Unit, onRemove: () -> Unit) {
  val edited = page.script.edited
  Ask(
    if (edited) stringResource(R.string.script_restore_title) else stringResource(R.string.script_delete_title, page.script.name),
    stringResource(if (edited) R.string.script_restore_body else R.string.script_delete_body), onDismiss,
  ) { close ->
    PetalButton(stringResource(if (edited) R.string.script_restore else R.string.script_delete_short), weight = Weight.SOLID_DANGER, height = 50.dp) { close(onRemove) }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
  }
}
