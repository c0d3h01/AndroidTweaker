package com.c0d3h01.androidtweaker.core.common

import javax.inject.Qualifier

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class IoDispatcher

/** Process-lifetime scope for work that must outlive a screen (engine runs, writes). */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope
