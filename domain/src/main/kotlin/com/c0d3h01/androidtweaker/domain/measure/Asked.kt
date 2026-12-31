package com.c0d3h01.androidtweaker.domain.measure

import kotlinx.serialization.json.Json

internal val json = Json { encodeDefaults = true }

/** Lets the Rust function [name] answer this. */
internal inline fun <reified Q, reified A> Q.asked(name: String): A =
  json.decodeFromString(Native.ask(name.encodeToByteArray(), json.encodeToString(this).encodeToByteArray()).decodeToString())
