package com.c0d3h01.androidtweaker.domain.access

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessModeTest {
  @Test fun shizukuModeFollowsTheServerUid() {
    assertEquals(AccessMode.SHIZUKU_ROOT, AccessMode.forShizukuUid(0))
    assertTrue(AccessMode.SHIZUKU_ROOT.isRoot)
    assertEquals(AccessMode.SHIZUKU, AccessMode.forShizukuUid(2000))
    assertFalse(AccessMode.SHIZUKU.isRoot)
    assertTrue(AccessMode.SHIZUKU.hasShell)
    assertEquals(AccessMode.NONE, AccessMode.forShizukuUid(10000))
    assertFalse(AccessMode.NONE.hasShell)
  }

  @Test fun persistedNamesAreStable() {
    assertEquals(listOf("ROOT", "SHIZUKU_ROOT", "SHIZUKU", "NONE"), AccessMode.entries.map { it.name })
    assertNull(AccessMode.fromName("GARBAGE"))
  }

  @Test fun rootProbeParsesManagerAndSelinux() {
    val info = RootInfo.parseProbe("selinux=Enforcing\nsu=/system/bin/su\nKernelSU\nv1.0.3\n")
    assertTrue(info.granted)
    assertEquals("KernelSU", info.manager)
    assertEquals("v1.0.3", info.managerVersion)
    assertEquals("Enforcing", info.selinux)
    assertEquals("/system/bin/su", info.suPath)
  }
}
