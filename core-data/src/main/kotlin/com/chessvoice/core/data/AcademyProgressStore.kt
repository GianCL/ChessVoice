package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Progreso y logros persistentes de la **Academia de ajedrez** (AUT-CHESSVOICE-19).
 */
@Serializable
data class AcademyProgressState(
    val schemaVersion: Int = 1,
    val completedLessonIds: Set<String> = emptySet(),
    val passedQuizModuleIds: Set<String> = emptySet(),
    val streakDays: Int = 0,
    val lastLessonEpochDay: Long = -1L,
    val unlockedBadges: Set<String> = emptySet()
) {
    val totalCompletedLessons: Int get() = completedLessonIds.size

    fun completedCountForModule(module: AcademyModule): Int =
        module.lessons.count { it.id in completedLessonIds }

    fun isModuleCompleted(module: AcademyModule): Boolean =
        module.lessons.all { it.id in completedLessonIds }

    fun moduleProgressFraction(module: AcademyModule): Float {
        if (module.lessons.isEmpty()) return 0f
        return (completedCountForModule(module).toFloat() / module.lessons.size.toFloat()).coerceIn(0f, 1f)
    }

    fun recordLessonCompleted(
        lessonId: String,
        epochDay: Long = System.currentTimeMillis() / 86_400_000L
    ): AcademyProgressState {
        val updatedLessons = completedLessonIds + lessonId
        val nextStreak = when {
            lastLessonEpochDay == epochDay -> streakDays.coerceAtLeast(1)
            lastLessonEpochDay == epochDay - 1L -> streakDays + 1
            else -> 1
        }
        val badges = unlockedBadges.toMutableSet()
        if (updatedLessons.isNotEmpty()) badges.add("first_lesson")
        if (updatedLessons.size >= 5) badges.add("five_lessons")
        if (updatedLessons.size >= AcademyCatalog.allLessons.size) badges.add("academy_graduate")
        if (nextStreak >= 3) badges.add("streak_3_days")

        val lesson = AcademyCatalog.lessonById(lessonId)
        if (lesson != null) {
            val mod = AcademyCatalog.moduleById(lesson.moduleId)
            if (mod != null && mod.lessons.all { it.id in updatedLessons }) {
                badges.add("completed_${mod.id}")
            }
        }

        return copy(
            completedLessonIds = updatedLessons,
            streakDays = nextStreak,
            lastLessonEpochDay = epochDay,
            unlockedBadges = badges
        )
    }

    fun recordQuizPassed(moduleId: String): AcademyProgressState {
        val updated = passedQuizModuleIds + moduleId
        val badges = unlockedBadges.toMutableSet()
        badges.add("quiz_$moduleId")
        if (updated.size >= AcademyCatalog.modules.size) {
            badges.add("all_quizzes_passed")
        }
        return copy(
            passedQuizModuleIds = updated,
            unlockedBadges = badges
        )
    }
}

/**
 * Almacén local atómico (`academy_progress_v1.json`) retrocompatible.
 */
class FileAcademyProgressStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): AcademyProgressState {
        if (!file.exists() || !file.isFile) return AcademyProgressState()
        return runCatching {
            json.decodeFromString<AcademyProgressState>(file.readText(Charsets.UTF_8))
        }.getOrElse { AcademyProgressState() }
    }

    @Synchronized
    fun save(state: AcademyProgressState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
