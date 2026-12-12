package dev.cyrinux.notifclaw

import org.junit.Assert.assertEquals
import org.junit.Test

class HealthTest {
    @Test fun noAccessWins() {
        assertEquals(Health.NO_ACCESS, Health.of(granted = false, connected = false))
        assertEquals(Health.NO_ACCESS, Health.of(granted = false, connected = true))
    }

    @Test fun grantedButNotBoundIsUnbound() {
        assertEquals(Health.UNBOUND, Health.of(granted = true, connected = false))
    }

    @Test fun grantedAndBoundIsOk() {
        assertEquals(Health.OK, Health.of(granted = true, connected = true))
    }

    @Test fun onlyUnboundNeedsRebind() {
        assertEquals(listOf(Health.UNBOUND), Health.entries.filter { it.needsRebind })
    }
}
