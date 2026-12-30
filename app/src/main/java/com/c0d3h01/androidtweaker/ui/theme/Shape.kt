package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A petal: two soft corners and two tight ones. Everything that can be pressed has it; round things only show data. */
fun petal(soft: Dp, tight: Dp) = RoundedCornerShape(topStart = soft, topEnd = tight, bottomEnd = soft, bottomStart = tight)

val AppShapes = Shapes(
  extraSmall = petal(10.dp, 4.dp),
  small = petal(16.dp, 5.dp),
  medium = petal(20.dp, 6.dp),
  large = petal(28.dp, 8.dp),
  extraLarge = petal(44.dp, 12.dp),
)
