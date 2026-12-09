package com.ezoic.capacitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdViewLoadGateTest {
  @Test
  fun firstLoadIsAllowed() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    assertEquals(AdViewLoadGate.State.LOADING, gate.state)
  }

  @Test
  fun loadWhileLoadingIsRejected() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    val error = assertThrows(IllegalStateException::class.java) { gate.begin("a") }
    assertEquals("Ad view a is already loading", error.message)
    assertEquals(AdViewLoadGate.State.LOADING, gate.state)
  }

  @Test
  fun loadAfterLoadedIsRejected() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    gate.onEvent("loaded")
    val error = assertThrows(IllegalStateException::class.java) { gate.begin("a") }
    assertEquals("Ad view a already has an ad", error.message)
  }

  @Test
  fun loadAfterFailureIsAllowed() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    gate.onEvent("failed")
    assertEquals(AdViewLoadGate.State.FAILED, gate.state)
    gate.begin("a")
    assertEquals(AdViewLoadGate.State.LOADING, gate.state)
  }

  @Test
  fun failedRefreshAfterLoadAllowsAReload() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    gate.onEvent("loaded")
    gate.onEvent("failed")
    gate.begin("a")
    assertEquals(AdViewLoadGate.State.LOADING, gate.state)
  }

  @Test
  fun otherEventsDoNotChangeState() {
    val gate = AdViewLoadGate()
    gate.begin("a")
    for (type in listOf("impression", "clicked", "sizeChanged", "opened", "closed")) gate.onEvent(type)
    assertEquals(AdViewLoadGate.State.LOADING, gate.state)
  }
}
