package com.c0d3h01.androidtweaker.domain.live

/** The last moments of one reading, oldest first and null where nothing was measured. */
class LiveHistory(private val length: Int = LENGTH) {
  private val shares = ArrayDeque<Float?>()

  val all: List<Float?> get() = List(length - shares.size) { null } + shares

  fun add(share: Float?) {
    if (shares.size == length) shares.removeFirst()
    shares.addLast(share)
  }

  fun clear() = shares.clear()

  companion object {
    const val LENGTH = 24
  }
}
