package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

@Composable
fun SearchField(query: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
  Field(query, hint, modifier.padding(bottom = 12.dp), Icons.Search, KeyboardOptions(imeAction = ImeAction.Search), onChange)

/** A line of text to fill in, with its [name] above. */
@Composable
fun WordField(text: String, name: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = Column(modifier.padding(bottom = 10.dp)) {
  Text(name, Modifier.padding(bottom = 3.dp).clearAndSetSemantics {}, style = Type.value.copy(fontSize = 13.5.sp), color = LocalPaint.current.ink2)
  Field(text, name, Modifier, null, KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), onChange)
}

@Composable
private fun Field(text: String, hint: String, modifier: Modifier, icon: ImageVector?, keyboard: KeyboardOptions, onChange: (String) -> Unit) {
  val paint = LocalPaint.current
  BasicTextField(
    text, onChange, modifier.fillMaxWidth().semantics { contentDescription = hint },
    textStyle = Type.body.copy(color = paint.ink), singleLine = true, cursorBrush = SolidColor(paint.mode.text),
    keyboardOptions = keyboard,
    decorationBox = { field ->
      Row(
        Modifier.clip(petal(20.dp, 6.dp)).background(paint.soft).heightIn(min = if (icon == null) 46.dp else 44.dp).padding(horizontal = if (icon == null) 14.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), tint = paint.ink2)
        Box(Modifier.weight(1f)) {
          if (text.isEmpty() && icon != null) Text(hint, style = Type.body, color = paint.ink2)
          field()
        }
      }
    },
  )
}
