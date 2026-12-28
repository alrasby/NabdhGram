#!/usr/bin/env python3
"""NabdhGram v1 finishing pass: fix real RTL badges, settings and input/bubble paint.

Run after the localized feature screens, without replacing Telegram's working
navigation, auth logic, media paths, update handlers or message data.
"""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-glass-v1-finishing.py TELEGRAM_SOURCE")
ui = Path(sys.argv[1]) / "TMessagesProj/src/main/java/org/telegram/ui"

def modify(relative, changes):
    path = ui / relative
    source = path.read_text(encoding="utf-8")
    for original, replacement, count in changes:
        found = source.count(original)
        if found != count:
            raise SystemExit(f"{relative}: anchor changed, expected {count}, found {found}: {original[:64]}")
        source = source.replace(original, replacement, count)
    path.write_text(source, encoding="utf-8")

# Bug report: custom SimpleTextView paints leftDrawable at x=0 even when
# name gravity is RIGHT. For Arabic names this falls *inside* the glyphs.
# Opt-in per contact-name view, not a global change to Telegram widgets.
modify("ActionBar/SimpleTextView.java", [
    (
        """    public void setTypeface(Typeface typeface) {
        textPaint.setTypeface(typeface);
    }""",
        """    public void setTypeface(Typeface typeface) {
        if (textPaint.getTypeface() == typeface) return;
        textPaint.setTypeface(typeface);
        // This view paints a cached StaticLayout. A new typeface changes
        // glyph widths and baselines; just invalidating leaves stale names.
        if (!recreateLayoutMaybe()) {
            requestLayout();
            invalidate();
        }
    }

    // Custom Telegram titles paint a StaticLayout, not an Android TextView.
    // Track their original size once so changing fonts/scales takes effect
    // immediately and does not compound the previous size.
    private float nabdhOriginalTextPx = -1f;
    private int nabdhOriginalTextStyle;
    private boolean nabdhNativeTextApplied;

    public void nabdhRefreshSelectedFont() {
        // The main home title is sized on every pass by ActionBar.onMeasure().
        // Generic font refresh must never cache/restore an earlier Paint size
        // onto this native title, including after reopening the dialogs.
        if (android.text.TextUtils.equals(getText(), "NabdhGram")) return;
        Typeface current = textPaint.getTypeface();
        if (current == null) return;
        boolean standard = nabdhNativeTextApplied
                || current.equals(Typeface.DEFAULT)
                || current.equals(Typeface.DEFAULT_BOLD)
                || current.equals(Typeface.SANS_SERIF)
                || current.equals(Typeface.create("sans-serif", Typeface.BOLD))
                || current.equals(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                || current.equals(Typeface.create("sans-serif-medium", Typeface.BOLD))
                || current.equals(AndroidUtilities.getTypeface("fonts/rregular.ttf"))
                || current.equals(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        if (!standard) {
            for (String filename : new String[]{"ReadexPro.ttf", "Vazirmatn.ttf",
                    "NotoSansArabic.ttf", "NotoSans.ttf", "Tajawal.ttf", "Rubik.ttf", "Alyamama.ttf"}) {
                Typeface candidate = AndroidUtilities.getTypeface("fonts/" + filename);
                if (candidate != null && (current.equals(candidate)
                        || current.equals(Typeface.create(candidate, Typeface.NORMAL))
                        || current.equals(Typeface.create(candidate, Typeface.BOLD)))) {
                    standard = true;
                    break;
                }
            }
        }
        // Never replace icon, math, code or specialty fonts.
        if (!standard) return;
        // Ignore uninitialized Paint sizes for ordinary SimpleTextView items.
        // The main NabdhGram ActionBar title was already excluded above.
        if (nabdhOriginalTextPx < 0f && textPaint.getTextSize() <= 0f) return;
        if (nabdhOriginalTextPx < 0f) {
            nabdhOriginalTextPx = textPaint.getTextSize();
            nabdhOriginalTextStyle = current.getStyle();
        }
        android.content.SharedPreferences preferences = getContext()
                .getSharedPreferences("nabdhgram_appearance", android.content.Context.MODE_PRIVATE);
        int scale = Math.max(85, Math.min(115,
                preferences.getInt("ui_scale_percent", 100)));
        // Match the source title weight with the chosen custom font. Do not
        // flatten bold channel/contact headings when changing families.
        boolean useMedium = (nabdhOriginalTextStyle & Typeface.BOLD) != 0;
        Typeface desired = AndroidUtilities.getTypeface(
                useMedium ? "fonts/rmedium.ttf" : "fonts/rregular.ttf");
        if (desired != null && !desired.equals(current)) {
            setTypeface(desired);
        }
        final int desiredPx = Math.max(1,
                Math.round(nabdhOriginalTextPx * scale / 100f));
        if (Math.abs(textPaint.getTextSize() - desiredPx) > 0.5f) {
            setTextSizePx(desiredPx);
        }
        nabdhNativeTextApplied = true;
    }""",
        1
    ),
    (
        "    public void setDrawablePadding(int value) {",
        """    private boolean nabdhRtlBadgeBeforeText;

    public void setNabdhRtlBadgeBeforeText(boolean enabled) {
        nabdhRtlBadgeBeforeText = enabled;
        invalidate();
    }

    public void setDrawablePadding(int value) {""",
        1
    ),
    (
        """            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL) {
                x += offsetX;
            }
            int y;
            if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.CENTER_VERTICAL) {
                y = (getMeasuredHeight() - leftDrawable.getIntrinsicHeight()) / 2 + leftDrawableTopPadding;""",
        """            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL) {
                x += offsetX;
            } else if (nabdhRtlBadgeBeforeText
                    && (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT) {
                // The layout reserves icon width but onDraw did not advance
                // textOffsetX for RIGHT gravity, so a full-width Arabic name
                // overlapped this icon. With textOffsetX fixed below, anchor
                // the badge to the actual translated glyph start for mixed
                // Arabic, Latin and emoji names.
                float lineLeft = layout != null && layout.getLineCount() > 0
                        ? layout.getLineLeft(0) : 0f;
                float visibleTextStart = offsetX
                        + leftDrawable.getIntrinsicWidth() + drawablePadding + lineLeft;
                x = Math.max(0, Math.round(visibleTextStart
                        - drawablePadding - leftDrawable.getIntrinsicWidth() - dp(4)));
            }
            int y;
            if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.CENTER_VERTICAL) {
                y = (getMeasuredHeight() - leftDrawable.getIntrinsicHeight()) / 2 + leftDrawableTopPadding;""",
        1
    ),
    (
        """            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT || (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL) {
                textOffsetX += drawablePadding + leftDrawable.getIntrinsicWidth();
            }
            totalWidth += drawablePadding + leftDrawable.getIntrinsicWidth();""",
        """            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT
                    || (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL
                    || (nabdhRtlBadgeBeforeText
                        && (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT)) {
                // RIGHT-gravity verified names also need this reserved space
                // in the actual draw translation, not only in createLayout().
                textOffsetX += drawablePadding + leftDrawable.getIntrinsicWidth();
            }
            totalWidth += drawablePadding + leftDrawable.getIntrinsicWidth();""",
        1
    ),
])
# Anchor the first-line glyphs to the RTL content edge, including names
# whose first visual run is Latin. Telegram's generic branch falls back to
# -8dp when StaticLayout.lineLeft is nonzero; the badge then lands *inside*
# Arabic/Latin mixed names even when its width was reserved correctly.
# Adjust only opted-in verified UserCell labels.
modify("ActionBar/SimpleTextView.java", [
    (
        """            offsetX += getPaddingLeft();
            int rightDrawableWidth = 0;""",
        """            if (nabdhRtlBadgeBeforeText
                    && (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT
                    && (leftDrawable != null || rightDrawable != null)
                    && layout != null && layout.getLineCount() > 0) {
                // Both Telegram bot-verification (leftDrawable) and premium
                // status (rightDrawable) can be present on this RTL name.
                // Align the GLYPHS to the same right edge as ordinary names,
                // then place both adornments after the visual left edge.
                int rightStatusSpace = rightDrawable != null && !rightDrawableHidden
                        && !rightDrawableOutside && !rightDrawableInside
                        ? (int) (rightDrawable.getIntrinsicWidth() * rightDrawableScale)
                            + drawablePadding : 0;
                offsetX = Math.round(width + rightStatusSpace - layout.getLineRight(0));
            }
            offsetX += getPaddingLeft();
            int rightDrawableWidth = 0;""",
        1
    ),
    (
        """        if (rightDrawable != null && !rightDrawableHidden && rightDrawableScale > 0 && !rightDrawableOutside && !rightDrawableInside) {
            int x = textOffsetX + textWidth + drawablePadding + (int) -scrollingOffset;
            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL ||
                    (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT) {
                x += offsetX;
            }
            int dw = (int) (rightDrawable.getIntrinsicWidth() * rightDrawableScale);
            int dh = (int) (rightDrawable.getIntrinsicHeight() * rightDrawableScale);""",
        """        if (rightDrawable != null && !rightDrawableHidden && rightDrawableScale > 0 && !rightDrawableOutside && !rightDrawableInside) {
            int x = textOffsetX + textWidth + drawablePadding + (int) -scrollingOffset;
            if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL ||
                    (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT) {
                x += offsetX;
            }
            int dw = (int) (rightDrawable.getIntrinsicWidth() * rightDrawableScale);
            int dh = (int) (rightDrawable.getIntrinsicHeight() * rightDrawableScale);
            if (nabdhRtlBadgeBeforeText
                    && (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.RIGHT
                    && layout != null && layout.getLineCount() > 0) {
                // Premium stars/emoji statuses are rightDrawable in Telegram.
                // For a right-aligned Arabic name their visual location is
                // AFTER the last glyph (to its left), never in the middle
                // of Arabic or mixed-script text.
                int verificationSpace = leftDrawable != null && !leftDrawableOutside
                        ? leftDrawable.getIntrinsicWidth() + drawablePadding : 0;
                x = Math.max(0, Math.round(offsetX + textOffsetX
                        + layout.getLineLeft(0) - verificationSpace
                        - dw - drawablePadding - dp(3)));
            }""",
        1
    ),
])

modify("Cells/UserCell.java", [
    (
        "        nameTextView.setDrawablePadding(dp(13));",
        """        nameTextView.setDrawablePadding(dp(8));
        nameTextView.setNabdhRtlBadgeBeforeText(LocaleController.isRTL);""",
        1
    ),
])

# Scope Glass styling to native SETTINGS rows. Preserve upstream's
# updateColors() implementation: Telegram 13.2.x adds ThemeBind.generation()
# caching to it. Inject the Glass final pass just before the following
# updateReorder() method, so old and new theme systems remain intact.
modify("Components/UniversalAdapter.java", [
    (
        "    private boolean applyBackground = true;",
        """    private boolean applyBackground = true;
    private boolean nabdhGlassSettings;

    public void setNabdhGlassSettings(boolean enabled) {
        nabdhGlassSettings = enabled;
    }""",
        1
    ),
    (
        """        }
    }

    public void updateReorder(RecyclerView.ViewHolder holder, boolean allowReorder) {""",
        """        }
        int type = holder.getItemViewType();
        if (nabdhGlassSettings && (type == VIEW_TYPE_TEXT_SETTINGS
                || type == VIEW_TYPE_TEXT || type == VIEW_TYPE_TEXT_CHECK
                || type == VIEW_TYPE_SWITCH || type == VIEW_TYPE_ICON_TEXT_CHECK)) {
            // Let Telegram finish its native theme binding first, then
            // re-apply Glass only to the opted-in Settings rows.
            org.telegram.ui.Components.NabdhGlassRowDecoration.applyCardStyle(
                    holder.itemView, true);
        }
    }

    public void updateReorder(RecyclerView.ViewHolder holder, boolean allowReorder) {""",
        1
    ),
])
# onBindViewHolder may reset a native row's background after updateColors.
# Re-apply the scoped Settings surface after the row has finished binding;
# otherwise the screenshot remains Telegram's original flat white list.
modify("Components/UniversalAdapter.java", [
    (
        """        if (item.bind != null) {
            item.bind.run(holder.itemView);
        }
    }

    private View findViewByItemObject(Object object) {""",
        """        if (item.bind != null) {
            item.bind.run(holder.itemView);
        }
        if (nabdhGlassSettings) {
            updateColors(holder);
        }
    }

    private View findViewByItemObject(Object object) {""",
        1
    ),
])
modify("SettingsActivity.java", [
    (
        "        listView.adapter.setApplyBackground(false);",
        """        listView.adapter.setApplyBackground(false);
        // Only the main Telegram Settings uses these additional
        // theme-aware inset Glass rows.
        listView.adapter.setNabdhGlassSettings(true);""",
        1
    ),
])

# Soft filled surfaces for number/country and code containers WITHOUT adding
# a second stroke. The upstream OutlineTextContainerView still paints the
# native focus/validation line and accessibility/keyboard behavior.
# Telegram 13.2.x refreshes ThemeBind colors inside onDraw() before
# drawing the native outline. Retain this new call and add the subtle fill
# below it, rather than replacing the whole draw routine.
outline_file = ui / "Components/OutlineTextContainerView.java"
outline_source = outline_file.read_text(encoding="utf-8")
legacy_outline_draw = """    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float textOffset ="""
modern_outline_draw = """    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        applyThemeColorsOnDraw();

        float textOffset ="""
if outline_source.count(legacy_outline_draw) == 1:
    outline_draw_anchor = legacy_outline_draw
elif outline_source.count(modern_outline_draw) == 1:
    outline_draw_anchor = modern_outline_draw
else:
    raise SystemExit("OutlineTextContainerView draw callback changed")
outline_glass_fill = """        if (nabdhSoftGlass && org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle()
                != org.telegram.ui.Components.NabdhAppearancePrefs.UI_CLASSIC) {
            int base = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider);
            nabdhSoftFillPaint.setColor(android.graphics.Color.rgb(
                    (android.graphics.Color.red(base) * 94 + android.graphics.Color.red(accent) * 6) / 100,
                    (android.graphics.Color.green(base) * 94 + android.graphics.Color.green(accent) * 6) / 100,
                    (android.graphics.Color.blue(base) * 94 + android.graphics.Color.blue(accent) * 6) / 100));
            canvas.drawRoundRect(AndroidUtilities.dp(2), AndroidUtilities.dp(3),
                    getWidth() - AndroidUtilities.dp(2), getHeight() - AndroidUtilities.dp(3),
                    AndroidUtilities.dp(org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle() == 3
                            ? 17 : org.telegram.ui.Components.NabdhAppearancePrefs.surfaceRadius()),
                    AndroidUtilities.dp(org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle() == 3
                            ? 17 : org.telegram.ui.Components.NabdhAppearancePrefs.surfaceRadius()), nabdhSoftFillPaint);
        }

"""
outline_draw_replacement = outline_draw_anchor.replace(
    "        float textOffset =", outline_glass_fill + "        float textOffset =")

modify("Components/OutlineTextContainerView.java", [
    (
        "    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);",
        """    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean nabdhSoftGlass;
    private boolean nabdhBorderless;
    private final Paint nabdhSoftFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public void setNabdhBorderless(boolean enabled) {
        nabdhBorderless = enabled;
        invalidate();
    }

    public void setNabdhSoftGlass(boolean enabled) {
        nabdhSoftGlass = enabled;
        invalidate();
    }""",
        1
    ),
    (outline_draw_anchor, outline_draw_replacement, 1),
    # Suppress only the outline strokes on the login phone/country fields.
    # Keep labels, input focus state and validation logic unchanged.
    ("""        canvas.save();
        rect.set(getPaddingLeft() + AndroidUtilities.dp(PADDING_LEFT - PADDING_TEXT),""",
     """        if (!nabdhBorderless) {
        canvas.save();
        rect.set(getPaddingLeft() + AndroidUtilities.dp(PADDING_LEFT - PADDING_TEXT),""", 1),
    ("""        canvas.drawLine(left, lineY, fromRight + (left - fromRight) * (useCenter ? titleProgress : 1f), lineY, outlinePaint);

        canvas.save();""",
     """        canvas.drawLine(left, lineY, fromRight + (left - fromRight) * (useCenter ? titleProgress : 1f), lineY, outlinePaint);
        }

        canvas.save();""", 1),
])
modify("LoginActivity.java", [
    (
        "countryOutlineView = new OutlineTextContainerView(context);",
        """countryOutlineView = new OutlineTextContainerView(context);
            countryOutlineView.setNabdhSoftGlass(true);
            countryOutlineView.setNabdhBorderless(true);""",
        1
    ),
    (
        "phoneOutlineView = new OutlineTextContainerView(context);",
        """phoneOutlineView = new OutlineTextContainerView(context);
            phoneOutlineView.setNabdhSoftGlass(true);
            phoneOutlineView.setNabdhBorderless(true);""",
        1
    ),
    (
        "outlineCodeField = new OutlineTextContainerView(context);",
        """outlineCodeField = new OutlineTextContainerView(context);
            outlineCodeField.setNabdhSoftGlass(true);""",
        1
    ),
    (
        "codeFieldContainer = new CodeFieldContainer(context) {",
        """codeFieldContainer = new CodeFieldContainer(context) {""",
        4
    ),
])

# All ordinary TEXT bubble colors, not merely the rare gradient branch.
# The original Telegram shape/tail stays intact, and grouped media is left
# to native code. The subtle colored fill is applied BEFORE the text is drawn.
modify("ActionBar/MessageDrawable.java", [
    (
        """                if (nabdhFrostedText) {
                    background.setAlpha(nabdhOriginalAlpha);
                }
                if (org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle() != org.telegram.ui.Components.NabdhAppearancePrefs.UI_CLASSIC && (currentType == TYPE_TEXT || currentType == TYPE_MEDIA) && !themePreview && !isSelected) {""",
        """                if (nabdhFrostedText) {
                    background.setAlpha(nabdhOriginalAlpha);
                }
                if (org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle() != org.telegram.ui.Components.NabdhAppearancePrefs.UI_CLASSIC && (currentType == TYPE_TEXT || currentType == TYPE_MEDIA) && !themePreview && !isSelected) {
                    // Semi-transparent theme accent under the message glyphs:
                    // makes Glass visible for cached solid native bubbles too.
                    int tint = getColor(isOut
                            ? Theme.key_chat_outBubbleShadow : Theme.key_chat_inBubbleShadow);
                    if (Color.alpha(tint) < 20) {
                        tint = getColor(Theme.key_chat_messagePanelText);
                    }
                    nabdhBubbleEdge.setStyle(Paint.Style.FILL);
                    nabdhBubbleEdge.setColor(tint);
                    nabdhBubbleEdge.setAlpha((int) ((org.telegram.ui.Components.NabdhAppearancePrefs.glassSurface() ? 42f : 0f) * alpha / 255f));
                    canvas.drawPath(makePath(), nabdhBubbleEdge);""",
        1
    ),
    (
        "nabdhBubbleEdge.setAlpha((int) (142f * alpha / 255f));",
        "nabdhBubbleEdge.setAlpha((int) (160f * alpha / 255f));",
        1
    ),
])
print("NabdhGram v1: fixed RTL badge placement, native settings Glass, login input surfaces, solid chat bubbles.")
