package com.c0d3h01.androidtweaker.core.common

import javax.inject.Qualifier

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class IoDispatcher

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class DefaultDispatcher

/** Process-lifetime scope for work that must outlive a screen (engine runs, writes). */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope
