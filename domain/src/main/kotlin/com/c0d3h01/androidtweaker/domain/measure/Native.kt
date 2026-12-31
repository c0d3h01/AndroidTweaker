package com.c0d3h01.androidtweaker.domain.measure

/**
 * The Rust functions in `measure/src/jni.rs`. They are bound by the names in here, and both
 * sides have to agree on the order of the values.
 */
internal object Native {
  init {
    System.loadLibrary("measure")
  }

  external fun newMeter(): Long

  external fun freeMeter(meter: Long)

  /** The smallest number stands for null. Fills [results], where NaN does. */
  external fun addReading(
    meter: Long, elapsedMs: Long, level: Int, charging: Boolean, plugged: Boolean, screenOn: Boolean,
    currentNow: Long, currentAverage: Long, counter: Long, designMah: Int, fullMah: Int, currentSysfs: LongArray, results: DoubleArray,
  )

  /** Question and answer are JSON; see [asked] and `measure/src/ask.rs`. */
  external fun ask(name: ByteArray, question: ByteArray): ByteArray

  /** [folders] and [files] are lists with one entry per line. */
  external fun readNodes(folders: ByteArray, files: ByteArray): ByteArray
}
