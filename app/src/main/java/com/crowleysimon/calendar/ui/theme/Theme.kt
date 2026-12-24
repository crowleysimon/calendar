package com.crowleysimon.calendar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme

/** Coral Red accent from the shared icon kit (#C63434 / #FF8A80). */
val CalendarAccent = FamilyAccent(
    lightPrimary = Color(0xFFC63434),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFCDCDC),
    lightOnPrimaryContainer = Color(0xFF540D0D),
    darkPrimary = Color(0xFFFF8A80),
    darkOnPrimary = Color(0xFF3B0906),
    darkPrimaryContainer = Color(0xFF591B18),
    darkOnPrimaryContainer = Color(0xFFFFD2CE),
)

@Composable
fun CalendarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    FamilyTheme(
        accent = CalendarAccent,
        darkTheme = darkTheme,
        content = content,
    )
}
