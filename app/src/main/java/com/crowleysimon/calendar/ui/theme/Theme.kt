package com.crowleysimon.calendar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme

/** Coral Red accent from the family-ui v2 14-app hue map (§4.2). */
val CalendarAccent = FamilyAccent(
    lightPrimary = Color(0xFFC43235),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFDECEC),
    lightOnPrimaryContainer = Color(0xFF4D0B0C),
    darkPrimary = Color(0xFFFF7B7E),
    darkOnPrimary = Color(0xFF1F0708),
    darkPrimaryContainer = Color(0xFF2B1516),
    darkOnPrimaryContainer = Color(0xFFFFD6D7),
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
