package eu.kanade.presentation.yomikku

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

data class YomikkuThemeSpec(
    val id: String,
    val label: String,
    val swatch: Color,
    val isDark: Boolean,
    val colorScheme: ColorScheme,
)

object YomikkuThemes {
    private const val PREF_NAME = "yomikku_theme_prefs"
    private const val KEY_THEME_ID = "selected_theme_id"

    val all: List<YomikkuThemeSpec> = listOf(
        YomikkuThemeSpec(
            id = "midnight",
            label = "Midnight",
            swatch = Color(0xFF3B82F6),
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF3B82F6),
                onPrimary = Color.White,
                primaryContainer = Color(0xFF1D3A6E),
                onPrimaryContainer = Color(0xFFDBEAFE),
                secondary = Color(0xFF60A5FA),
                background = Color(0xFF0B0F17),
                onBackground = Color(0xFFE5EAF3),
                surface = Color(0xFF131A26),
                onSurface = Color(0xFFE5EAF3),
                surfaceVariant = Color(0xFF1C2638),
                onSurfaceVariant = Color(0xFF9AA8BF),
                surfaceContainerLowest = Color(0xFF080B12),
                surfaceContainerLow = Color(0xFF101622),
                surfaceContainer = Color(0xFF131A26),
                surfaceContainerHigh = Color(0xFF1A2333),
                surfaceContainerHighest = Color(0xFF222E42),
            ),
        ),
        YomikkuThemeSpec(
            id = "oled",
            label = "Obsidian OLED",
            swatch = Color(0xFF22D3EE),
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF22D3EE),
                onPrimary = Color(0xFF00141A),
                primaryContainer = Color(0xFF0E4A56),
                onPrimaryContainer = Color(0xFFCFFAFE),
                secondary = Color(0xFF67E8F9),
                background = Color(0xFF000000),
                onBackground = Color(0xFFF4F4F5),
                surface = Color(0xFF0E0E10),
                onSurface = Color(0xFFF4F4F5),
                surfaceVariant = Color(0xFF18181B),
                onSurfaceVariant = Color(0xFFA1A1AA),
                surfaceContainerLowest = Color(0xFF000000),
                surfaceContainerLow = Color(0xFF09090B),
                surfaceContainer = Color(0xFF0E0E10),
                surfaceContainerHigh = Color(0xFF18181B),
                surfaceContainerHighest = Color(0xFF27272A),
            ),
        ),
        YomikkuThemeSpec(
            id = "amber",
            label = "Amber Dusk",
            swatch = Color(0xFFF59E0B),
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFFF59E0B),
                onPrimary = Color(0xFF1A1100),
                primaryContainer = Color(0xFF5C3A05),
                onPrimaryContainer = Color(0xFFFEF3C7),
                secondary = Color(0xFFFBBF24),
                background = Color(0xFF14100C),
                onBackground = Color(0xFFF5EFE6),
                surface = Color(0xFF1F1913),
                onSurface = Color(0xFFF5EFE6),
                surfaceVariant = Color(0xFF2B221A),
                onSurfaceVariant = Color(0xFFB8A99A),
                surfaceContainerLowest = Color(0xFF0E0B08),
                surfaceContainerLow = Color(0xFF19140F),
                surfaceContainer = Color(0xFF1F1913),
                surfaceContainerHigh = Color(0xFF292119),
                surfaceContainerHighest = Color(0xFF33291F),
            ),
        ),
        YomikkuThemeSpec(
            id = "emerald",
            label = "Emerald Forest",
            swatch = Color(0xFF10B981),
            isDark = true,
            colorScheme = darkColorScheme(
                primary = Color(0xFF10B981),
                onPrimary = Color(0xFF001C13),
                primaryContainer = Color(0xFF0B4A35),
                onPrimaryContainer = Color(0xFFD1FAE5),
                secondary = Color(0xFF34D399),
                background = Color(0xFF0A1412),
                onBackground = Color(0xFFE6F4F0),
                surface = Color(0xFF12211E),
                onSurface = Color(0xFFE6F4F0),
                surfaceVariant = Color(0xFF1B302C),
                onSurfaceVariant = Color(0xFF98B5AE),
                surfaceContainerLowest = Color(0xFF070E0C),
                surfaceContainerLow = Color(0xFF0D1916),
                surfaceContainer = Color(0xFF12211E),
                surfaceContainerHigh = Color(0xFF192D29),
                surfaceContainerHighest = Color(0xFF213A35),
            ),
        ),
        YomikkuThemeSpec(
            id = "paper",
            label = "Crisp Paper",
            swatch = Color(0xFF2563EB),
            isDark = false,
            colorScheme = lightColorScheme(
                primary = Color(0xFF2563EB),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDBEAFE),
                onPrimaryContainer = Color(0xFF1E3A8A),
                secondary = Color(0xFF3B82F6),
                background = Color(0xFFF6F4EF),
                onBackground = Color(0xFF1C1917),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF1C1917),
                surfaceVariant = Color(0xFFEBE7DE),
                onSurfaceVariant = Color(0xFF57534E),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFFAF8F4),
                surfaceContainer = Color(0xFFF6F4EF),
                surfaceContainerHigh = Color(0xFFEEECE5),
                surfaceContainerHighest = Color(0xFFE6E2D9),
            ),
        ),
    )

    val activeThemeId: MutableState<String> = mutableStateOf("midnight")

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        activeThemeId.value = prefs.getString(KEY_THEME_ID, "midnight") ?: "midnight"
    }

    fun selectTheme(context: Context, id: String) {
        val valid = all.firstOrNull { it.id == id }?.id ?: "midnight"
        activeThemeId.value = valid
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_ID, valid)
            .apply()
    }

    fun current(): YomikkuThemeSpec {
        return all.firstOrNull { it.id == activeThemeId.value } ?: all.first()
    }
}
