package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.*
import org.junit.Test

class SevenActsTest {
    private val session = StarPoolSession().apply { configureJourney(EndingSequenceV3.ARRIVE_Z) }
    private val story = SevenActs().apply { start(false, session) }
    private val end = EndingSequenceV3()
    private fun frame(move: Boolean = false) {
        val dt = 0.025f
        story.tick(dt, session, end)
        if (move) {
            session.stepSwim(0, 1)
            session.handStroke(0.03f, true, true)
            session.toggleChapter("key_tab")
            session.stepSwim(0,-1)
        }
        session.activeSwim.advance(dt)
        val event = end.tick(dt, session.chapter == StarPoolChapter.DEEP_OCEAN && (story.act == Act.LIGHT || story.act == Act.FREE), session.deepSwim.z, move,
            story.allowHealing)
        if (event == EndingEvent.RISE_STARTED) session.surface()
        session.inputLocked = end.locksInput || !story.swims
    }

    @Test fun guidedSwimWindowsAndShallowLimit() {
        repeat(118 * 40) { frame() }
        assertEquals(Act.FISH, story.act)
        session.handStroke(.22f, true, true)
        assertEquals(.11f, session.shallowSwim.targetZ, .001f)
        repeat(2 * 40) { frame() }
        session.handStroke(.22f, true, true)
        assertEquals(.33f, session.shallowSwim.targetZ, .001f)
        repeat(15) { session.handStroke(.25f, true, true) }
        assertEquals(2.4f, session.shallowSwim.targetZ, .001f)
        assertEquals(StarPoolChapter.SHALLOW_REEF, session.chapter)
        repeat(85 * 40) { frame() }
        assertEquals(Act.WHALE, story.act)
        session.handStroke(.25f, true, true)
        assertEquals(0f, session.deepSwim.targetZ, 0f)
        repeat(56 * 40) { frame() }
        assertEquals(Act.LIGHT, story.act)
        session.handStroke(.25f, true, true)
        assertEquals(.25f, session.deepSwim.targetZ, .001f)
    }

    @Test fun gentleStrokesRespondEvenAtLimitAndNeverSkipBreathing() {
        repeat(400) { frame() }
        session.stepSwim(0,1)
        assertEquals(.2f, session.shallowSwim.targetZ, .001f)
        repeat(20) { session.handStroke(.3f, true, true) }
        assertEquals(.6f, session.shallowSwim.targetZ, .001f)
        assertEquals(21, session.strokeCount)
        repeat(40*40) { frame(true) }
        assertEquals(Act.BREATH, story.act)
        assertEquals(.6f, session.shallowSwim.z, .001f)
        repeat(34*40) { frame(true) }
        assertEquals(Act.BREATH, story.act)
        repeat(2*40) { frame() }
        assertEquals(Act.FISH, story.act)
        assertTrue(session.earlySwim)
        repeat(34*40) { frame() }
        assertFalse(session.earlySwim)
        session.stepSwim(0,1)
        assertEquals(1f, session.shallowSwim.targetZ, .001f)
    }

    private fun journey(move: Boolean) {
        val acts = linkedSetOf<Act>()
        var ticks = 0
        while (!end.showReplay && ticks++ < 18000) {
            frame(move)
            acts.add(story.act)
            if (story.act.ordinal < Act.DESCENT.ordinal) assertEquals(StarPoolChapter.SHALLOW_REEF,session.chapter)
            if (story.act == Act.WHALE) assertEquals(0f,session.deepSwim.z,0f)
        }
        assertEquals(Act.values().dropLast(1),acts.toList())
        assertTrue(end.showReplay)
        assertTrue(ticks/40 in (if (move) 347..363 else 374..381))
        assertEquals(2,session.switchCount)
        assertEquals(StarPoolChapter.SHALLOW_REEF,session.chapter)
    }
    @Test fun everySpokenPromptHasTimeAndAudio() {
        val folder = java.io.File("src/main/assets/guide")
        val rows = folder.resolve("lines.tsv").readLines().associate { row ->
            val (name, seconds, line) = row.split('\t')
            val bytes = folder.resolve("$name.wav").length()
            assertTrue(name, bytes in 20000L..950000L)
            assertEquals(name, seconds.toFloat(), bytes/48000f, 0.02f)
            line to seconds.toFloat()
        }
        val used = mutableSetOf<String>()
        fun verify(text: String, duration: Float) {
            assertTrue(text, rows.getValue(text) <= duration)
            used.add(text)
        }
        repeat(17500) {
            frame()
            val cue = story.cue
            if (cue != null) {
                for (hands in listOf(false,true)) for (forward in listOf(false,true)) {
                    verify(story.prompt(hands,forward)!!,cue.duration)
                }
            }
        }
        EndingSequenceV3.LINES.forEach { verify(it,4.1f) }
        verify(EndingSequenceV3.END_TITLE, 4f)
        assertEquals(39,used.size)
        assertEquals(used,rows.keys)
    }

    @Test fun narrationLeavesSilenceAndDoesNotRepeatOnInputChange() {
        val lengths = java.io.File("src/main/assets/guide/lines.tsv").readLines().associate {
            val (_, seconds, line) = it.split('\t')
            line to seconds.toFloat()
        }
        for (useHands in listOf(false, true)) {
            val schedule = NarrationSchedule()
            session.restart()
            story.start(false,session)
            end.reset()
            val spoken = mutableListOf<String>()
            var until = 0f
            repeat(17500) { tick ->
                frame()
                schedule.next(story, useHands || tick%7 == 0, tick%5 != 0, end)?.let { line ->
                    val now = tick * 0.025f
                    assertTrue("Short pause before $line: ${now - until}", now - until >= 1.7f)
                    until = now + lengths.getValue(line)
                    spoken.add(line)
                }
            }
            assertEquals(33, spoken.size)
            assertEquals(2, spoken.count { it == "慢慢呼气" })
            assertEquals(EndingSequenceV3.END_TITLE, spoken.last())
        }
    }

    @Test fun endOfThreadMatchesTheStarInWorldSpace() {
        assertEquals(DeepRoute.STAR_X, DeepRoute.side(DeepRoute.END), 0.001f)
        assertEquals(DeepRoute.STAR_Z + DeepRoute.END, -EndingStageV3.DISTANCE, 0.001f)
        assertEquals(DeepRoute.STAR_Y, EndingStageV3.STAR_Y + DeepRoute.lift(DeepRoute.END), 0.001f)
        for (i in 1..1200) {
            val z = i * 0.01f
            assertTrue(kotlin.math.abs(DeepRoute.side(z) - DeepRoute.side(z-.01f)) < .005f)
            assertTrue(kotlin.math.abs(DeepRoute.lift(z) - DeepRoute.lift(z-.01f)) < .002f)
        }
    }

    @Test fun followingLightUsesDistanceAndStopsForEncounters() {
        repeat(11200) { frame() }
        assertEquals(Act.LIGHT,story.act)
        val swim = session.deepSwim
        assertTrue(swim.z in 3f..5f)
        assertEquals(EndingPhase.IDLE,end.phase)
        val goal = swim.targetZ
        story.linger()
        repeat(150) { frame() }
        assertEquals(goal,swim.targetZ,0.001f)
        repeat(1600) {
            frame()
            if (swim.z < 9f) assertEquals(0f,end.presence,0f)
            if (swim.z < 11.95f) assertFalse(story.gathering)
        }
        assertEquals(12f, swim.z, .01f)
        assertEquals(0f, swim.sceneX + DeepRoute.STAR_X, .01f)
        assertEquals(EndingPhase.ARRIVED,end.phase)
    }

    @Test fun explorationShowsTheSpiritButNeverLocksOrSurfaces() {
        val seq = EndingSequenceV3()
        repeat(2000) { seq.tick(.025f,true,12f,true,allowHealing=false) }
        assertEquals(EndingPhase.ARRIVED,seq.phase)
        assertFalse(seq.locksInput)
        repeat(200) { seq.tick(.025f,true,6f,false,allowHealing=false) }
        assertEquals(0f,seq.presence,0f)
    }

    @Test fun passiveJourneyCompletesWithoutHands() = journey(false)
    @Test fun repeatedInputCannotSkipActs() = journey(true)
    @Test fun explorationThenReplay() {
        journey(false)
        end.reset()
        session.restart()
        story.start(true,session)
        assertTrue(session.switchTo(StarPoolChapter.DEEP_OCEAN,"explore"))
        repeat(1800) { frame(true) }
        assertEquals(Act.FREE,story.act)
        assertEquals(EndingPhase.IDLE,end.phase)
        session.restart()
        story.start(false,session)
        assertTrue(session.guided)
        assertFalse(session.switchTo(StarPoolChapter.DEEP_OCEAN,"portal_tap"))
        journeyAgain()
    }
    private fun journeyAgain() {
        repeat(18000) { frame() }
        assertTrue(end.showReplay)
        assertEquals(Act.RETURN,story.act)
    }
    @Test fun waitingForDeepAssetsCannotSkipWhale() {
        session.beginBackgroundDeepLoad()
        repeat(9600) { frame() }
        assertEquals(Act.DESCENT,story.act)
        session.markDeepReady()
        repeat(10) { frame() }
        assertEquals(Act.DESCENT,story.act)
        repeat(600) { frame() }
        assertEquals(StarPoolChapter.DEEP_OCEAN,session.chapter)
        assertEquals(Act.WHALE,story.act)
    }
    @Test fun promptsFollowAvailableInput() {
        repeat(1400) { frame() }
        assertTrue(story.prompt(true,false)!!.contains("手"))
        assertFalse(story.prompt(false,false)!!.contains("手"))
        repeat(3480) { frame() }
        assertEquals(Act.FISH, story.act)
        assertTrue(story.prompt(false,true)!!.contains("前行"))
        assertFalse(story.prompt(true,false)!!.contains("前行"))
    }

    @Test fun twoBreathsAreInPhase() {
        repeat(1802) { frame() }
        assertEquals(Act.BREATH,story.act)
        repeat(480) { frame() }
        repeat(2) {
            assertTrue(story.breath < 0.01f)
            repeat(200) { frame() }
            assertTrue(story.breath > 0.99f)
            repeat(200) { frame() }
        }
    }
}
