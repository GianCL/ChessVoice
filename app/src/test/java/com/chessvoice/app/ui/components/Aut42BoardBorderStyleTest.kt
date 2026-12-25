package com.chessvoice.app.ui.components

import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardBorderStyle
import com.chessvoice.core.data.BoardCoordinateStyle
import com.chessvoice.core.data.FileAppPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut42BoardBorderStyleTest {

    @Test
    fun `AppPreferences persists all 3 border styles with safe fallback`() {
        assertEquals(BoardBorderStyle.SOLID, AppPreferences().resolvedBorderStyle())
        val tmp = File.createTempFile("prefs_border_", ".json")
        try {
            val store = FileAppPreferencesStore(tmp)
            for (style in BoardBorderStyle.entries) {
                store.save(AppPreferences(showCoordinates = true).withBorderStyle(style))
                assertEquals(style, store.load().resolvedBorderStyle())
            }
            store.save(AppPreferences(borderStyleName = "UNKNOWN_BORDER"))
            assertEquals(BoardBorderStyle.SOLID, store.load().resolvedBorderStyle())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `shouldDrawOuterCoordinates hides on false compactPreview and INSIDE`() {
        assertTrue(shouldDrawOuterCoordinates(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.EDGES))
        assertTrue(shouldDrawOuterCoordinates(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.KIDS_BOLD))
        assertTrue(shouldDrawOuterCoordinates(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.ALL_SIDES))
        assertFalse(shouldDrawOuterCoordinates(showCoordinates = false, compactPreview = false, coordinateStyle = BoardCoordinateStyle.EDGES))
        assertFalse(shouldDrawOuterCoordinates(showCoordinates = true, compactPreview = true, coordinateStyle = BoardCoordinateStyle.EDGES))
        assertFalse(shouldDrawOuterCoordinates(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.INSIDE))
    }

    @Test
    fun `shouldDrawAllFourOuterSides is always true for active outer coordinates`() {
        assertTrue(shouldDrawAllFourOuterSides(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.EDGES))
        assertTrue(shouldDrawAllFourOuterSides(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.KIDS_BOLD))
        assertTrue(shouldDrawAllFourOuterSides(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.ALL_SIDES))
        assertFalse(shouldDrawAllFourOuterSides(showCoordinates = false, compactPreview = false, coordinateStyle = BoardCoordinateStyle.EDGES))
        assertFalse(shouldDrawAllFourOuterSides(showCoordinates = true, compactPreview = false, coordinateStyle = BoardCoordinateStyle.INSIDE))
    }
}
