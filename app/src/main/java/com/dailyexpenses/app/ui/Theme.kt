package com.dailyexpenses.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun DailyExpensesTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF8AB4FF))
        else -> lightColorScheme(primary = Color(0xFF1F5EDB))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

val incomeColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF5EDB8A) else Color(0xFF15803D)

val expenseColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF9A62) else Color(0xFFC2410C)

val warnColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFC857) else Color(0xFFB45309)
