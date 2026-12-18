package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.*
import org.junit.Test

class EncounterLightTest {
    @Test fun waveReachesFishInOrder() {
        assertEquals(1f, EncounterLight.pulse(.15f, 1), .001f)
        assertEquals(0f, EncounterLight.pulse(.15f, 5), .001f)
        assertEquals(1f, EncounterLight.pulse(.45f, 5), .001f)
    }

    @Test fun lightReturnsToRest() {
        for (i in 0..5) {
            assertEquals(0f, EncounterLight.pulse(0f,i), 0f)
            assertEquals(0f, EncounterLight.pulse(2f,i), 0f)
            assertTrue(EncounterLight.pulse(.6f,i) > EncounterLight.pulse(1.3f,i))
        }
    }
}
