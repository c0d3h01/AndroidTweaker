package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

@Composable
fun SearchField(query: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
  val paint = LocalPaint.current
  BasicTextField(
    query, onChange, modifier.fillMaxWidth().padding(bottom = 22.dp).semantics { contentDescription = hint },
    textStyle = Type.body.copy(color = paint.ink), singleLine = true, cursorBrush = SolidColor(paint.mode.text),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    decorationBox = { field ->
      Row(
        Modifier.clip(petal(24.dp, 7.dp)).background(paint.soft).heightIn(min = 50.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Search, null, Modifier.size(19.dp), tint = paint.ink2)
        Box(Modifier.weight(1f)) {
          if (query.isEmpty()) Text(hint, style = Type.body, color = paint.ink2)
          field()
        }
      }
    },
  )
}
