package com.click.browser.engine.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VpnLifecyclePolicyTest {
    @Test
    fun awaitsRequestedVpnStateAndReturnsNullWhenItIsNotObserved() = runBlocking {
        val running = MutableStateFlow(false)
        val start = launch { running.value = true }
        assertEquals(true, awaitVpnRunningState(running, expectedOn = true, timeoutMillis = 1_000L))
        start.join()

        val stop = launch { running.value = false }
        assertEquals(false, awaitVpnRunningState(running, expectedOn = false, timeoutMillis = 1_000L))
        stop.join()

        assertNull(awaitVpnRunningState(running, expectedOn = true, timeoutMillis = 50L))
    }
}
