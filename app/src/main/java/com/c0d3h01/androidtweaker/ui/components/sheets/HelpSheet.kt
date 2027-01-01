package com.c0d3h01.androidtweaker.ui.components.sheets

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint

/** What a page is for, in a few sentences. */
@Composable
fun HelpSheet(@StringRes title: Int, @StringRes text: Int, named: Boolean = false, onDismiss: () -> Unit) =
  // "About heat", but "About CPU usage", and a page with a name of its own keeps it.
  Sheet(stringResource(R.string.help_about, stringResource(title).let { if (named || it.take(2).all(Char::isUpperCase)) it else it.replaceFirstChar(Char::lowercase) }), onDismiss) {
    Lead(stringResource(text), color = LocalPaint.current.ink)
  }
