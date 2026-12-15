package dev.katto.app

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Semantic values from the Katto Núcleo bundle, with the A1 dark error correction.
internal data class NucleoColors(
    val background: Color,
    val elevated: Color,
    val soft: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val onBrand: Color,
    // The pressed foreground can differ when one foreground cannot meet AA on every state.
    val onBrandPressed: Color,
    val brand: Color,
    val brandHover: Color,
    val brandPressed: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
    val success: Color,
    val warning: Color,
)

internal val LocalNucleoColors = staticCompositionLocalOf { nucleoColors(ThemePalette.ORIGINAL, false) }
internal val LocalKattoIsDark = staticCompositionLocalOf { false }

private val darkError = Color(0xFFF485A4)
private val lightError = Color(0xFFB42318)
private val error50 = Color(0xFFFEF3F2)
private val darkErrorContainer = Color(0xFF4A1D24)

internal fun nucleoChartColors(palette: ThemePalette, dark: Boolean): List<Color> = when (palette) {
    ThemePalette.ORIGINAL -> if (dark) listOf(Color(0xFFEE8A7D), Color(0xFFF5B8AF), Color(0xFFBFB7B3), Color(0xFF7A736F), Color(0xFFE05A44))
        else listOf(Color(0xFFC92A1D), Color(0xFFEE8A7D), Color(0xFF9A918D), Color(0xFF5C5552), Color(0xFFF5B8AF))
    ThemePalette.BRASA -> if (dark) listOf(Color(0xFFE29A63), Color(0xFFEDBE97), Color(0xFFC9B8A8), Color(0xFF85705C), Color(0xFFD67A3E))
        else listOf(Color(0xFFB44A12), Color(0xFFE29A63), Color(0xFFA08B78), Color(0xFF6B5546), Color(0xFFEDBE97))
    ThemePalette.MARE -> if (dark) listOf(Color(0xFF7FB0B3), Color(0xFFB2D2D3), Color(0xFFB2C4C6), Color(0xFF71868A), Color(0xFF4A8A90))
        else listOf(Color(0xFF166E78), Color(0xFF7FB0B3), Color(0xFF8FA3A5), Color(0xFF4A5E60), Color(0xFFB2D2D3))
    ThemePalette.MUSGO -> if (dark) listOf(Color(0xFF9FB973), Color(0xFFC2D3A3), Color(0xFFBEC7AC), Color(0xFF7D8A6B), Color(0xFF7A9A4E))
        else listOf(Color(0xFF4E7027), Color(0xFF9FB973), Color(0xFF96A184), Color(0xFF55614A), Color(0xFFC2D3A3))
}

internal fun nucleoColors(palette: ThemePalette, dark: Boolean): NucleoColors = when (palette) {
    ThemePalette.ORIGINAL -> if (dark) NucleoColors(
        background = Color(0xFF141211),
        elevated = Color(0xFF1F1C1A),
        soft = Color(0xFF2E1A16),
        border = Color(0xFF373130),
        ink = Color(0xFFF7F5F4),
        muted = Color(0xFFBFB7B3),
        onBrand = Color(0xFF1A1514),
        onBrandPressed = Color(0xFF1A1514),
        brand = Color(0xFFEE8A7D),
        brandHover = Color(0xFFF5B8AF),
        brandPressed = Color(0xFFE05A44),
        error = darkError,
        onError = Color(0xFF1A1514),
        errorContainer = darkErrorContainer,
        onErrorContainer = darkError,
        disabledContainer = Color(0xFF3F3F3F),
        disabledContent = Color(0xFFA0ACB9),
        success = Color(0xFF6FCF97),
        warning = Color(0xFFF0B25C),
    ) else NucleoColors(
        background = Color(0xFFF7F5F4),
        elevated = Color(0xFFFFFFFF),
        soft = Color(0xFFFDF0EE),
        border = Color(0xFFDDD7D4),
        ink = Color(0xFF1A1514),
        muted = Color(0xFF5C5552),
        onBrand = Color(0xFFFFFFFF),
        onBrandPressed = Color(0xFFFFFFFF),
        brand = Color(0xFFC92A1D),
        brandHover = Color(0xFFA92318),
        brandPressed = Color(0xFF8A1E15),
        error = lightError,
        onError = Color.White,
        errorContainer = Color(0xFFFDE8E7),
        onErrorContainer = Color(0xFF7F1D1D),
        disabledContainer = Color(0xFFE2E7EA),
        disabledContent = Color(0xFF606873),
        success = Color(0xFF067647),
        warning = Color(0xFFB54708),
    )
    ThemePalette.BRASA -> if (dark) NucleoColors(
        background = Color(0xFF141310),
        elevated = Color(0xFF201C17),
        soft = Color(0xFF33200F),
        border = Color(0xFF3A332A),
        ink = Color(0xFFF7F2EC),
        muted = Color(0xFFC9B8A8),
        onBrand = Color(0xFF221105),
        onBrandPressed = Color(0xFF221105),
        brand = Color(0xFFE29A63),
        brandHover = Color(0xFFEDBE97),
        brandPressed = Color(0xFFD67A3E),
        error = darkError,
        onError = Color(0xFF211711),
        errorContainer = darkErrorContainer,
        onErrorContainer = darkError,
        disabledContainer = Color(0xFF3F3F3F),
        disabledContent = Color(0xFFA0ACB9),
        success = Color(0xFF6FCF97),
        warning = Color(0xFFF0B25C),
    ) else NucleoColors(
        background = Color(0xFFF8F4F1),
        elevated = Color(0xFFFFFFFF),
        soft = Color(0xFFFBF1E8),
        border = Color(0xFFDED3C8),
        ink = Color(0xFF211711),
        muted = Color(0xFF6B5546),
        onBrand = Color(0xFFFFFFFF),
        onBrandPressed = Color(0xFFFFFFFF),
        brand = Color(0xFFB44A12),
        brandHover = Color(0xFF96400F),
        brandPressed = Color(0xFF78340E),
        error = lightError,
        onError = Color.White,
        errorContainer = error50,
        onErrorContainer = lightError,
        disabledContainer = Color(0xFFE2E7EA),
        disabledContent = Color(0xFF606873),
        success = Color(0xFF067647),
        warning = Color(0xFFB54708),
    )
    ThemePalette.MARE -> if (dark) NucleoColors(
        background = Color(0xFF121417),
        elevated = Color(0xFF1D2124),
        soft = Color(0xFF16303A),
        border = Color(0xFF343C3F),
        ink = Color(0xFFF2F6F6),
        muted = Color(0xFFB2C4C6),
        onBrand = Color(0xFF05272B),
        onBrandPressed = Color(0xFF121417),
        brand = Color(0xFF7FB0B3),
        brandHover = Color(0xFFB2D2D3),
        brandPressed = Color(0xFF4A8A90),
        error = darkError,
        onError = Color(0xFF131C1D),
        errorContainer = darkErrorContainer,
        onErrorContainer = darkError,
        disabledContainer = Color(0xFF3F3F3F),
        disabledContent = Color(0xFFA0ACB9),
        success = Color(0xFF6FCF97),
        warning = Color(0xFFF0B25C),
    ) else NucleoColors(
        background = Color(0xFFEFF4F4),
        elevated = Color(0xFFFFFFFF),
        soft = Color(0xFFEDF4F4),
        border = Color(0xFFCCD8D8),
        ink = Color(0xFF131C1D),
        muted = Color(0xFF4A5E60),
        onBrand = Color(0xFFFFFFFF),
        onBrandPressed = Color(0xFFFFFFFF),
        brand = Color(0xFF166E78),
        brandHover = Color(0xFF125C64),
        brandPressed = Color(0xFF0F4A51),
        error = lightError,
        onError = Color.White,
        errorContainer = error50,
        onErrorContainer = lightError,
        disabledContainer = Color(0xFFE2E7EA),
        disabledContent = Color(0xFF606873),
        success = Color(0xFF067647),
        warning = Color(0xFFB54708),
    )
    ThemePalette.MUSGO -> if (dark) NucleoColors(
        background = Color(0xFF131511),
        elevated = Color(0xFF1E211A),
        soft = Color(0xFF26331A),
        border = Color(0xFF363B2D),
        ink = Color(0xFFF4F6EE),
        muted = Color(0xFFBEC7AC),
        onBrand = Color(0xFF131A06),
        onBrandPressed = Color(0xFF131A06),
        brand = Color(0xFF9FB973),
        brandHover = Color(0xFFC2D3A3),
        brandPressed = Color(0xFF7A9A4E),
        error = darkError,
        onError = Color(0xFF1C2413),
        errorContainer = darkErrorContainer,
        onErrorContainer = darkError,
        disabledContainer = Color(0xFF3F3F3F),
        disabledContent = Color(0xFFA0ACB9),
        success = Color(0xFF6FCF97),
        warning = Color(0xFFF0B25C),
    ) else NucleoColors(
        background = Color(0xFFF2F4EC),
        elevated = Color(0xFFFFFFFF),
        soft = Color(0xFFF0F3E8),
        border = Color(0xFFD3DBC2),
        ink = Color(0xFF1C2413),
        muted = Color(0xFF55614A),
        onBrand = Color(0xFFFFFFFF),
        onBrandPressed = Color(0xFFFFFFFF),
        brand = Color(0xFF4E7027),
        brandHover = Color(0xFF415E22),
        brandPressed = Color(0xFF354D1D),
        error = lightError,
        onError = Color.White,
        errorContainer = error50,
        onErrorContainer = lightError,
        disabledContainer = Color(0xFFE2E7EA),
        disabledContent = Color(0xFF606873),
        success = Color(0xFF067647),
        warning = Color(0xFFB54708),
    )
}
