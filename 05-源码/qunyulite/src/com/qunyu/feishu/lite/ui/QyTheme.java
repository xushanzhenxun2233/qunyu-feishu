package com.qunyu.feishu.lite.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

import com.qunyu.feishu.lite.core.Repo;

/**
 * Material Design 3 色彩方案与主题初始化。
 * - Android 12（API 31）及以上：优先读取系统壁纸动态取色（Monet）的 tonal palettes
 *   （system_accent1/2/3、system_neutral1/2），按 M3 浅色 / 深色 scheme 组合，整机配色跟随壁纸；
 * - 取不到动态色时回退到品牌种子色 #2F6BFF 生成的全套色调。
 * 浅色 / 深色两套 scheme，跟随系统或手动指定。
 */
public final class QyTheme {
    public static boolean dark = false;
    /** 当前是否正在使用 Android 12+ 壁纸动态取色 */
    public static boolean dynamic = false;
    public static float density = 3f;

    // 回退用固定配色 · 浅色
    private static final int L_PRIMARY = 0xFF0554D6, L_ON_PRIMARY = 0xFFFFFFFF;
    private static final int L_PRIMARY_CONTAINER = 0xFFE1E0FF, L_ON_PRIMARY_CONTAINER = 0xFF011849;
    private static final int L_SECONDARY = 0xFF5D5C76, L_ON_SECONDARY = 0xFFFFFFFF;
    private static final int L_SECONDARY_CONTAINER = 0xFFE1E0FE, L_ON_SECONDARY_CONTAINER = 0xFF181A2F;
    private static final int L_TERTIARY = 0xFF1D6A53, L_ON_TERTIARY = 0xFFFFFFFF;
    private static final int L_TERTIARY_CONTAINER = 0xFFA6F2D5, L_ON_TERTIARY_CONTAINER = 0xFF002117;
    private static final int L_ERROR = 0xFFBA1A1A, L_ON_ERROR = 0xFFFFFFFF;
    private static final int L_ERROR_CONTAINER = 0xFFFFDAD6, L_ON_ERROR_CONTAINER = 0xFF410002;
    private static final int L_SURFACE = 0xFFFCFCFF, L_ON_SURFACE = 0xFF1B1B20;
    private static final int L_SURFACE_VARIANT = 0xFFE2E1F0, L_ON_SURFACE_VARIANT = 0xFF464652;
    private static final int L_OUTLINE = 0xFF767683, L_OUTLINE_VARIANT = 0xFFC6C5D4;
    private static final int L_SC_LOWEST = 0xFFFFFFFF, L_SC_LOW = 0xFFF0F0F8, L_SC = 0xFFEEEDF5;
    private static final int L_SC_HIGH = 0xFFE8E7EF, L_SC_HIGHEST = 0xFFE2E2E9;
    private static final int L_INVERSE_SURFACE = 0xFF303036, L_INVERSE_ON_SURFACE = 0xFFF0F0F8, L_INVERSE_PRIMARY = 0xFFC2C1FE;

    // 回退用固定配色 · 深色
    private static final int D_PRIMARY = 0xFFC2C1FE, D_ON_PRIMARY = 0xFF012B75;
    private static final int D_PRIMARY_CONTAINER = 0xFF033FA4, D_ON_PRIMARY_CONTAINER = 0xFFE1E0FF;
    private static final int D_SECONDARY = 0xFFC5C4E2, D_ON_SECONDARY = 0xFF2E2E46;
    private static final int D_SECONDARY_CONTAINER = 0xFF45445D, D_ON_SECONDARY_CONTAINER = 0xFFE1E0FE;
    private static final int D_TERTIARY = 0xFF8AD5BA, D_ON_TERTIARY = 0xFF003829;
    private static final int D_TERTIARY_CONTAINER = 0xFF01513D, D_ON_TERTIARY_CONTAINER = 0xFFA6F2D5;
    private static final int D_ERROR = 0xFFFFB4AB, D_ON_ERROR = 0xFF690005;
    private static final int D_ERROR_CONTAINER = 0xFF93000A, D_ON_ERROR_CONTAINER = 0xFFFFDAD6;
    private static final int D_SURFACE = 0xFF131318, D_ON_SURFACE = 0xFFE2E2E9;
    private static final int D_SURFACE_VARIANT = 0xFF464652, D_ON_SURFACE_VARIANT = 0xFFC6C5D4;
    private static final int D_OUTLINE = 0xFF908F9D, D_OUTLINE_VARIANT = 0xFF464652;
    private static final int D_SC_LOWEST = 0xFF0E0D14, D_SC_LOW = 0xFF1B1B20, D_SC = 0xFF1F1F25;
    private static final int D_SC_HIGH = 0xFF2A292F, D_SC_HIGHEST = 0xFF34343A;
    private static final int D_INVERSE_SURFACE = 0xFFE2E2E9, D_INVERSE_ON_SURFACE = 0xFF303036, D_INVERSE_PRIMARY = 0xFF0554D6;

    public static int primary, onPrimary, primaryContainer, onPrimaryContainer;
    public static int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
    public static int tertiary, onTertiary, tertiaryContainer, onTertiaryContainer;
    public static int error, onError, errorContainer, onErrorContainer;
    public static int surface, onSurface, surfaceVariant, onSurfaceVariant, outline, outlineVariant;
    public static int scLowest, scLow, sc, scHigh, scHighest;
    public static int inverseSurface, inverseOnSurface, inversePrimary, scrim = 0xFF000000;

    private QyTheme() {}

    public static void init(Context ctx) {
        density = ctx.getResources().getDisplayMetrics().density;
        int mode = Repo.get(ctx).themeMode();
        boolean night = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = mode == 2 || (mode == 0 && night);
        dynamic = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                applyDynamic(ctx, dark);
                dynamic = true;
                return;
            } catch (Throwable ignored) {
                dynamic = false;
            }
        }
        applyFixed(dark);
    }

    private static void applyFixed(boolean dark) {
        if (dark) {
            primary = D_PRIMARY; onPrimary = D_ON_PRIMARY; primaryContainer = D_PRIMARY_CONTAINER; onPrimaryContainer = D_ON_PRIMARY_CONTAINER;
            secondary = D_SECONDARY; onSecondary = D_ON_SECONDARY; secondaryContainer = D_SECONDARY_CONTAINER; onSecondaryContainer = D_ON_SECONDARY_CONTAINER;
            tertiary = D_TERTIARY; onTertiary = D_ON_TERTIARY; tertiaryContainer = D_TERTIARY_CONTAINER; onTertiaryContainer = D_ON_TERTIARY_CONTAINER;
            error = D_ERROR; onError = D_ON_ERROR; errorContainer = D_ERROR_CONTAINER; onErrorContainer = D_ON_ERROR_CONTAINER;
            surface = D_SURFACE; onSurface = D_ON_SURFACE; surfaceVariant = D_SURFACE_VARIANT; onSurfaceVariant = D_ON_SURFACE_VARIANT;
            outline = D_OUTLINE; outlineVariant = D_OUTLINE_VARIANT;
            scLowest = D_SC_LOWEST; scLow = D_SC_LOW; sc = D_SC; scHigh = D_SC_HIGH; scHighest = D_SC_HIGHEST;
            inverseSurface = D_INVERSE_SURFACE; inverseOnSurface = D_INVERSE_ON_SURFACE; inversePrimary = D_INVERSE_PRIMARY;
        } else {
            primary = L_PRIMARY; onPrimary = L_ON_PRIMARY; primaryContainer = L_PRIMARY_CONTAINER; onPrimaryContainer = L_ON_PRIMARY_CONTAINER;
            secondary = L_SECONDARY; onSecondary = L_ON_SECONDARY; secondaryContainer = L_SECONDARY_CONTAINER; onSecondaryContainer = L_ON_SECONDARY_CONTAINER;
            tertiary = L_TERTIARY; onTertiary = L_ON_TERTIARY; tertiaryContainer = L_TERTIARY_CONTAINER; onTertiaryContainer = L_ON_TERTIARY_CONTAINER;
            error = L_ERROR; onError = L_ON_ERROR; errorContainer = L_ERROR_CONTAINER; onErrorContainer = L_ON_ERROR_CONTAINER;
            surface = L_SURFACE; onSurface = L_ON_SURFACE; surfaceVariant = L_SURFACE_VARIANT; onSurfaceVariant = L_ON_SURFACE_VARIANT;
            outline = L_OUTLINE; outlineVariant = L_OUTLINE_VARIANT;
            scLowest = L_SC_LOWEST; scLow = L_SC_LOW; sc = L_SC; scHigh = L_SC_HIGH; scHighest = L_SC_HIGHEST;
            inverseSurface = L_INVERSE_SURFACE; inverseOnSurface = L_INVERSE_ON_SURFACE; inversePrimary = L_INVERSE_PRIMARY;
        }
    }

    /**
     * Android 12+ Monet 动态取色：系统为壁纸生成的 tonal palette 资源
     * （_0 最亮 / _1000 最暗，_100≈tone90 … _900≈tone10）。任一资源缺失会抛异常，由 init 回退固定配色。
     */
    private static void applyDynamic(Context ctx, boolean dark) {
        if (!dark) {
            primary = ctx.getColor(android.R.color.system_accent1_600);
            onPrimary = 0xFFFFFFFF;
            primaryContainer = ctx.getColor(android.R.color.system_accent1_100);
            onPrimaryContainer = ctx.getColor(android.R.color.system_accent1_900);
            secondary = ctx.getColor(android.R.color.system_accent2_600);
            onSecondary = 0xFFFFFFFF;
            secondaryContainer = ctx.getColor(android.R.color.system_accent2_100);
            onSecondaryContainer = ctx.getColor(android.R.color.system_accent2_900);
            tertiary = ctx.getColor(android.R.color.system_accent3_600);
            onTertiary = 0xFFFFFFFF;
            tertiaryContainer = ctx.getColor(android.R.color.system_accent3_100);
            onTertiaryContainer = ctx.getColor(android.R.color.system_accent3_900);
            error = L_ERROR; onError = L_ON_ERROR; errorContainer = L_ERROR_CONTAINER; onErrorContainer = L_ON_ERROR_CONTAINER;
            surface = ctx.getColor(android.R.color.system_neutral1_0);
            onSurface = ctx.getColor(android.R.color.system_neutral1_900);
            surfaceVariant = ctx.getColor(android.R.color.system_neutral2_100);
            onSurfaceVariant = ctx.getColor(android.R.color.system_neutral2_800);
            outline = ctx.getColor(android.R.color.system_neutral2_500);
            outlineVariant = ctx.getColor(android.R.color.system_neutral2_300);
            scLowest = mix(surface, 0xFFFFFFFF, 0.55f);
            scLow = mix(surface, onSurface, 0.04f);
            sc = mix(surface, onSurface, 0.06f);
            scHigh = mix(surface, onSurface, 0.09f);
            scHighest = mix(surface, onSurface, 0.12f);
            inverseSurface = ctx.getColor(android.R.color.system_neutral1_800);
            inverseOnSurface = ctx.getColor(android.R.color.system_neutral1_100);
            inversePrimary = ctx.getColor(android.R.color.system_accent1_200);
        } else {
            primary = ctx.getColor(android.R.color.system_accent1_200);
            onPrimary = ctx.getColor(android.R.color.system_accent1_900);
            primaryContainer = ctx.getColor(android.R.color.system_accent1_700);
            onPrimaryContainer = ctx.getColor(android.R.color.system_accent1_100);
            secondary = ctx.getColor(android.R.color.system_accent2_200);
            onSecondary = ctx.getColor(android.R.color.system_accent2_900);
            secondaryContainer = ctx.getColor(android.R.color.system_accent2_700);
            onSecondaryContainer = ctx.getColor(android.R.color.system_accent2_100);
            tertiary = ctx.getColor(android.R.color.system_accent3_200);
            onTertiary = ctx.getColor(android.R.color.system_accent3_900);
            tertiaryContainer = ctx.getColor(android.R.color.system_accent3_700);
            onTertiaryContainer = ctx.getColor(android.R.color.system_accent3_100);
            error = D_ERROR; onError = D_ON_ERROR; errorContainer = D_ERROR_CONTAINER; onErrorContainer = D_ON_ERROR_CONTAINER;
            surface = ctx.getColor(android.R.color.system_neutral1_900);
            onSurface = ctx.getColor(android.R.color.system_neutral1_100);
            surfaceVariant = ctx.getColor(android.R.color.system_neutral2_700);
            onSurfaceVariant = ctx.getColor(android.R.color.system_neutral2_200);
            outline = ctx.getColor(android.R.color.system_neutral2_500);
            outlineVariant = ctx.getColor(android.R.color.system_neutral2_700);
            scLowest = mix(surface, 0xFF000000, 0.40f);
            scLow = mix(surface, 0xFFFFFFFF, 0.04f);
            sc = mix(surface, 0xFFFFFFFF, 0.07f);
            scHigh = mix(surface, 0xFFFFFFFF, 0.12f);
            scHighest = mix(surface, 0xFFFFFFFF, 0.18f);
            inverseSurface = ctx.getColor(android.R.color.system_neutral1_100);
            inverseOnSurface = ctx.getColor(android.R.color.system_neutral1_900);
            inversePrimary = ctx.getColor(android.R.color.system_accent1_600);
        }
    }

    private static int mix(int c1, int c2, float f) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = Math.round(r1 + (r2 - r1) * f);
        int g = Math.round(g1 + (g2 - g1) * f);
        int b = Math.round(b1 + (b2 - b1) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** 依据当前主题取颜色（用于 Application 初始化前也能安全取值） */
    public static int surfaceOf(Context ctx) {
        init(ctx);
        return surface;
    }
}
