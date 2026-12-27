package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R

@Composable
fun SearchField(query: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = OutlinedTextField(
  value = query,
  onValueChange = onChange,
  leadingIcon = { Icon(Icons.Rounded.Search, null) },
  placeholder = { Text(stringResource(R.string.action_search)) },
  singleLine = true,
  shape = MaterialTheme.shapes.medium,
  modifier = modifier.fillMaxWidth(),
)
