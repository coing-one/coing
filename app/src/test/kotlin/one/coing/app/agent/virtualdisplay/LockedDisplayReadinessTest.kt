package one.coing.app.agent.virtualdisplay

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedDisplayReadinessTest {
    @Test
    fun waitsForPowerStateToReachOn() {
        var time = 0L
        val states = listOf(Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_ON).iterator()
        assertTrue(VirtualDisplayController.awaitDisplayOn({}, { time }, { time += it }, states::next))
        assertEquals(100L, time)
    }

    @Test
    fun returnsFailureWhenDisplayStaysOff() {
        var time = 0L
        assertFalse(VirtualDisplayController.awaitDisplayOn({}, { time }, { time += it }) { Display.STATE_OFF })
        assertEquals(2_000L, time)
    }

    @Test
    fun returnsFailureImmediatelyWhenDisplayDisappears() {
        var time = 0L
        assertFalse(VirtualDisplayController.awaitDisplayOn({}, { time }, { time += it }) { null })
        assertEquals(0L, time)
    }
}
