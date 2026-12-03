package com.c0d3h01.androidtweaker.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplyReportTest {
  @Test
  fun parsesTheLastSummaryLine() {
    val output = "write: a 1 -> 2\nsummary: written=1 unchanged=0 missing=0 failed=0\nsummary: written=42 unchanged=7 missing=19 failed=2\n"
    val report = ApplyReport.parse(output)
    assertEquals(ApplyReport(42, 7, 19, 2), report)
    assertEquals(51, report!!.supported)
  }

  @Test
  fun olderEnginesHaveNoReport() {
    assertNull(ApplyReport.parse("Applied balanced"))
  }

  @Test
  fun restoreStockNeedsRoot() {
    assertTrue(EngineCommand.RestoreStock.requiresRoot)
    assertEquals("stock restore", EngineCommand.RestoreStock.args)
  }
}
