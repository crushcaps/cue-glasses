package com.cueglasses.app.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenCommandsTest {
    @Test
    fun detectsLookPhrases() {
        assertTrue(SpokenCommands.wantsPhoto("Look at this"))
        assertTrue(SpokenCommands.wantsPhoto("Hey, what is this?"))
        assertTrue(SpokenCommands.wantsPhoto("What am I looking at right now"))
        assertFalse(SpokenCommands.wantsPhoto("What's on my calendar?"))
    }

    @Test
    fun detectsStopPhrases() {
        assertTrue(SpokenCommands.isStop("Stop"))
        assertTrue(SpokenCommands.isStop("that's all"))
        assertTrue(SpokenCommands.isStop("Goodbye Cue"))
        assertFalse(SpokenCommands.isStop("stop by the store later"))
        assertFalse(SpokenCommands.isStop("What's the weather?"))
    }
}
