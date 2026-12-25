package com.chessvoice.app.ui.components

import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardCoordinateStyle
import com.chessvoice.core.data.FileAppPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut40BoardCoordinatesTest {

    @Test
    fun `AppPreferences defaults to showCoordinates true and EDGES style`() {
        val prefs = AppPreferences()
        assertTrue(prefs.showCoordinates)
        assertEquals(BoardCoordinateStyle.EDGES, prefs.resolvedCoordinateStyle())
    }

    @Test
    fun `FileAppPreferencesStore persists coordinate toggle and all styles`() {
        val tmp = File.createTempFile("prefs_coords_", ".json")
        try {
            val store = FileAppPreferencesStore(tmp)
            for (style in BoardCoordinateStyle.entries) {
                store.save(
                    AppPreferences()
                        .copy(showCoordinates = style != BoardCoordinateStyle.INSIDE)
                        .withCoordinateStyle(style)
                )
                val loaded = store.load()
                assertEquals(style, loaded.resolvedCoordinateStyle())
                assertEquals(style != BoardCoordinateStyle.INSIDE, loaded.showCoordinates)
            }
            // Valor desconocido debe degradar seguro a EDGES
            store.save(AppPreferences(coordinateStyleName = "FUTURE_STYLE"))
            assertEquals(BoardCoordinateStyle.EDGES, store.load().resolvedCoordinateStyle())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `withCoordinateStyle keeps showCoordinates untouched`() {
        val hidden = AppPreferences(showCoordinates = false).withCoordinateStyle(BoardCoordinateStyle.KIDS_BOLD)
        assertFalse(hidden.showCoordinates)
        assertEquals(BoardCoordinateStyle.KIDS_BOLD, hidden.resolvedCoordinateStyle())
    }
}
