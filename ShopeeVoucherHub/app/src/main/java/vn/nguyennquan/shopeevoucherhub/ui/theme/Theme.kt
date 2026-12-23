package vn.nguyennquan.shopeevoucherhub.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import vn.nguyennquan.shopeevoucherhub.data.prefs.ThemeMode

@Immutable
data class Tone(val container: Color, val content: Color)

/** Màu cuống vé theo loại ưu đãi, để phân biệt giảm tiền, freeship và hoàn Xu khi lướt nhanh. */
@Immutable
data class HubColors(val discount: Tone, val freeship: Tone, val coin: Tone, val neutral: Tone, val hero: Tone)

private val LightHub = HubColors(
    discount = Tone(Color(0xFFFFE6D5), Color(0xFFA8340A)),
    freeship = Tone(Color(0xFFD5F0EB), Color(0xFF0B5F58)),
    coin = Tone(Color(0xFFFDEDBF), Color(0xFF7A4F00)),
    neutral = Tone(Color(0xFFE5E8EC), Color(0xFF434B57)),
    hero = Tone(Color(0xFFC2410C), Color.White),
)
private val DarkHub = HubColors(
    discount = Tone(Color(0xFF4A2412), Color(0xFFFFB78F)),
    freeship = Tone(Color(0xFF123A37), Color(0xFF8ADBD0)),
    coin = Tone(Color(0xFF40310C), Color(0xFFF3CE73)),
    neutral = Tone(Color(0xFF33373D), Color(0xFFC6CCD5)),
    hero = Tone(Color(0xFF9A3412), Color.White),
)
val LocalHubColors = staticCompositionLocalOf { LightHub }

private val Light = lightColorScheme(
    primary = Color(0xFFC2410C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE6D5), onPrimaryContainer = Color(0xFF6B2207),
    secondary = Color(0xFF434B57), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6D5), onSecondaryContainer = Color(0xFF6B2207),
    background = Color(0xFFF3F4F6), onBackground = Color(0xFF1E2227),
    surface = Color(0xFFF3F4F6), onSurface = Color(0xFF1E2227),
    surfaceVariant = Color(0xFFE5E8EC), onSurfaceVariant = Color(0xFF555D69),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9ECEF),
    outline = Color(0xFF858D99), outlineVariant = Color(0xFFD3D8DE),
    error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFA06B), onPrimary = Color(0xFF4A1802),
    primaryContainer = Color(0xFF5A2A14), onPrimaryContainer = Color(0xFFFFDBC7),
    secondary = Color(0xFFC6CCD5), onSecondary = Color(0xFF262B32),
    secondaryContainer = Color(0xFF5A2A14), onSecondaryContainer = Color(0xFFFFDBC7),
    background = Color(0xFF131416), onBackground = Color(0xFFE7E9EC),
    surface = Color(0xFF131416), onSurface = Color(0xFFE7E9EC),
    surfaceVariant = Color(0xFF33373D), onSurfaceVariant = Color(0xFFABB2BC),
    surfaceContainerLowest = Color(0xFF1D1F22), surfaceContainerLow = Color(0xFF1D1F22), surfaceContainer = Color(0xFF1D1F22),
    surfaceContainerHigh = Color(0xFF26292D), surfaceContainerHighest = Color(0xFF30343A),
    outline = Color(0xFF7E8590), outlineVariant = Color(0xFF3A3F46),
)

/** Chữ hẹp, đậm như trên tem giá; chỉ dùng cho con số. */
private val PriceFont = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), weight = FontWeight.Bold),
)
val PriceText = TextStyle(fontFamily = PriceFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 30.sp)

private val HubTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(letterSpacing = 0.sp),
    )
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun HubTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalHubColors provides if (dark) DarkHub else LightHub) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = HubTypography, content = content)
    }
}
