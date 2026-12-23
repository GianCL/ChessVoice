package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut19AcademyProgressStoreTest {

    @Test
    fun persistsProgressTracksStreakAndUnlocksBadgesAtomically() {
        val tmp = File.createTempFile("academy_progress_test_", ".json")
        try {
            tmp.delete()
            val store = FileAcademyProgressStore(tmp)
            val empty = store.load()
            assertEquals(0, empty.totalCompletedLessons)

            var state = empty.recordLessonCompleted("f_01", epochDay = 100L)
            assertEquals(1, state.streakDays)
            assertTrue("first_lesson" in state.unlockedBadges)

            state = state.recordLessonCompleted("f_02", epochDay = 101L)
            assertEquals(2, state.streakDays)

            state = state.recordLessonCompleted("f_03", epochDay = 102L)
            assertEquals(3, state.streakDays)
            assertTrue("streak_3_days" in state.unlockedBadges)
            assertTrue("completed_mod_01_fundamentals" in state.unlockedBadges)

            state = state.recordQuizPassed("mod_01_fundamentals")
            assertTrue("quiz_mod_01_fundamentals" in state.unlockedBadges)

            store.save(state)
            val reloaded = store.load()
            val mod1 = AcademyCatalog.moduleById("mod_01_fundamentals")!!
            assertTrue(reloaded.isModuleCompleted(mod1))
            assertEquals(1.0f, reloaded.moduleProgressFraction(mod1), 0.001f)
            assertEquals(3, reloaded.totalCompletedLessons)
            assertEquals(3, reloaded.streakDays)
        } finally {
            tmp.delete()
        }
    }
}
