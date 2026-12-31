package com.c0d3h01.androidtweaker.ui.components.sheets

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint

/** What a page is for, in a few sentences. */
@Composable
fun HelpSheet(@StringRes title: Int, @StringRes text: Int, onDismiss: () -> Unit) =
  // "About heat", but "About CPU usage".
  Sheet(stringResource(R.string.help_about, stringResource(title).let { if (it.take(2).all(Char::isUpperCase)) it else it.replaceFirstChar(Char::lowercase) }), onDismiss) {
    Lead(stringResource(text), small = true, color = LocalPaint.current.ink)
  }
