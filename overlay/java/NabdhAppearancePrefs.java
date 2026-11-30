package org.telegram.ui.Components;

import android.content.Context;
import android.content.SharedPreferences;
import org.telegram.messenger.R;

/** Private, theme-aware first-party icon styles. Telegram navigation is untouched. */
public final class NabdhAppearancePrefs {
    private static final String STORE = "nabdh_appearance_packs_v1";
    public static final String CLASSIC = "classic";
    public static final String DUOTONE = "duotone";
    public static final String LINEAR = "linear";
    public static final String NABDH_GLASS = "pulse_glass";
    // Independent from Telegram themeconfig and from icon_style.
    private static final String UI_STYLE = "ui_style_v2";
    public static final int UI_CLASSIC = 0, UI_MATERIAL = 1, UI_GLASS = 2, UI_HYBRID = 3;
    // Retain the NabdhGram appearance for users who never picked a style.
    private static final int DEFAULT_UI_STYLE = UI_HYBRID;
    private static volatile int cachedUiStyle = -1;
    public static int uiStyle() {
        int value = cachedUiStyle;
        if (value >= 0) return value;
        Context context = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (context == null) return DEFAULT_UI_STYLE;
        value = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
                .getInt(UI_STYLE, DEFAULT_UI_STYLE);
        cachedUiStyle = value >= UI_CLASSIC && value <= UI_HYBRID ? value : DEFAULT_UI_STYLE;
        return cachedUiStyle;
    }
    public static void setUiStyle(Context context, int style) {
        if (style < 0 || style > 3) throw new IllegalArgumentException("Invalid UI style");
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putInt(UI_STYLE, style).apply();
        cachedUiStyle = style;
    }
    public static boolean glassSurface() { return uiStyle() >= UI_GLASS; }
    public static boolean isClassic() { return uiStyle() == UI_CLASSIC; }
    public static int surfaceRadius() {
        switch (uiStyle()) {
            case UI_CLASSIC: return 0;
            case UI_MATERIAL: return 16;
            case UI_GLASS: return 24;
            default: return 20;
        }
    }
    private NabdhAppearancePrefs() {}

    public static String iconStyle(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
        String style = prefs.getString("icon_style", null);
        if (style == null) {
            // Preserve the legacy explicit Duotone selection; otherwise use Glass.
            return prefs.getBoolean("nabdh_duotone", false) ? DUOTONE : NABDH_GLASS;
        }
        if (!isValid(style)) {
            // Retire Bold without losing user settings. Invalid values also recover safely.
            prefs.edit().putString("icon_style", NABDH_GLASS).putBoolean("nabdh_duotone", false).apply();
            return NABDH_GLASS;
        }
        return style;
    }

    private static boolean isValid(String style) {
        return CLASSIC.equals(style) || DUOTONE.equals(style)
                || LINEAR.equals(style) || NABDH_GLASS.equals(style);
    }

    public static void setIconStyle(Context context, String style) {
        if (!isValid(style)) throw new IllegalArgumentException("Invalid icon pack");
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                .putString("icon_style", style)
                .putBoolean("nabdh_duotone", DUOTONE.equals(style)).apply();
    }

    /** Backward compatibility with V1 preference code and existing user installs. */
    public static boolean isDuotone(Context context) {
        return DUOTONE.equals(iconStyle(context));
    }
    public static void setDuotone(Context context, boolean on) {
        setIconStyle(context, on ? DUOTONE : CLASSIC);
    }

    public static boolean useNabdhNotification(Context context) {
        return context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
                .getBoolean("nabdh_notification", false);
    }
    public static void setNabdhNotification(Context context, boolean selected) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
                .putBoolean("nabdh_notification", selected).apply();
    }
    public static int notificationIcon(Context context) {
        return useNabdhNotification(context)
                ? R.drawable.nabdh_notification_symbol : R.drawable.notification;
    }

    /** One registry covers every approved original settings/tool resource. */
    public static int icon(Context context, int original) {
        return NabdhIconRegistry.resolve(iconStyle(context), original);
    }

    /** Intrinsic Glass colors must survive Monet; other packs keep theme tint. */
    public static void applyIconTint(android.widget.ImageView image, int resource, int accent) {
        if (NabdhIconRegistry.isGlass(resource)) {
            image.clearColorFilter();
        } else {
            image.setColorFilter(accent);
        }
    }
}
