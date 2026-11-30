#!/usr/bin/env python3
"""Register four user-approved NabdhGram .attheme assets as bundled Telegram themes.

Never decode/re-encode theme bytes: embedded WPS JPEG wallpapers must survive.
Optional until the binary assets are added to branding/themes in the GitHub repo.
"""
from pathlib import Path
import hashlib
import sys
import zipfile

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-bundled-themes.py TELEGRAM_SOURCE")

root = Path(sys.argv[1])
themes = [
    ("nabdh_siri_refined.attheme", "NabdhGram • Siri Glass Refined", 0xFFEDEFF0, 0xFFDFE0E4, 0xFFDBDCD8,
     "75f9d70c9714d3a87c2531cf664627d60994caf2f3366663a3351c3edfac6497"),
    ("nabdh_soft_mint.attheme", "NabdhGram • Soft Mint", 0xFFE5F3F2, 0xFFD8EDEA, 0xFFB6E9D5,
     "2e1d755c59c640b1dd191ac4eda18e8232dc75347b6bef66dc1f80f094dfd011"),
    ("nabdh_dark.attheme", "NabdhGram • Dark Glass", 0xFF101B24, 0xFF203740, 0xFF24454A,
     "fc06d71577698ae0cf6b8879e5175274d5d0def85de1a1369dbaa0ca0627a617"),
    ("nabdh_sand.attheme", "NabdhGram • Gray Avalanche Sand", 0xFFD4C4AE, 0xFFE4D7C6, 0xFFD7C8B7,
     "b32ed42b89ac7375e7fddbe6833a506e89fe25436651696af5ff4346a5c46f7f"),
]
THEME_ORDER = {
    "nabdh_soft_mint.attheme": 1,
    "nabdh_siri_refined.attheme": 2,
    "nabdh_sand.attheme": 3,
    "nabdh_dark.attheme": 4,
}
# Accept the validated existing archive until the new binary ZIP is staged.
# Select each preview palette only after verifying the matching asset digest.
UPDATED_THEME_SPECS = {
    "nabdh_siri_refined.attheme": (
        "ec27974ab1930be4a6015d5d907d11acd3fcf08ac79f834d539958abb8a5b2a6",
        0xFFF0F7F5, 0xFFF8FCFB, 0xFFDFF2F0),
    "nabdh_soft_mint.attheme": (
        "2e1d755c59c640b1dd191ac4eda18e8232dc75347b6bef66dc1f80f094dfd011",
        0xFFECF5F3, 0xFFFFFFFF, 0xFFE5F3F2),
    "nabdh_dark.attheme": (
        "fc06d71577698ae0cf6b8879e5175274d5d0def85de1a1369dbaa0ca0627a617",
        0xFF101B24, 0xFF223942, 0xFF275157),
    "nabdh_sand.attheme": (
        "9d81f3276c1db4f0f6edc88aa6d82fbf3338c961407948fe5084a4f5e15f255b",
        0xFFF3ECE0, 0xFFF3E8D7, 0xFFD7C0A8),
}


def resolve_verified_theme(spec, data):
    filename, name, background, incoming, outgoing, old_digest = spec
    digest = hashlib.sha256(data).hexdigest()
    updated_digest, updated_bg, updated_in, updated_out = UPDATED_THEME_SPECS[filename]
    if digest == updated_digest:
        # The updated assets use embedded WPS JPEGs, including Sand which
        # previously referenced a WLS remote wallpaper. Verify the bytes
        # before replacing anything in the Telegram build checkout.
        from PIL import Image
        from io import BytesIO
        marker = data.find(b"WPS\n")
        if marker < 0 or data[marker + 4:marker + 7] != b"\xff\xd8\xff":
            raise SystemExit("Missing embedded JPEG wallpaper: " + filename)
        try:
            with Image.open(BytesIO(data[marker + 4:])) as wallpaper:
                wallpaper.verify()
        except Exception as error:
            raise SystemExit("Invalid bundled wallpaper " + filename + ": " + str(error))
        return filename, name, updated_bg, updated_in, updated_out, updated_digest
    if digest == old_digest:
        return spec
    raise SystemExit("Unrecognized SHA-256 for " + filename + ": " + digest)


asset_dir = Path(__file__).resolve().parents[1] / "branding" / "themes"
archive = asset_dir / "NabdhGram_Bundled_Themes.zip"
available = [asset_dir / spec[0] for spec in themes]
verified_themes = []
verified_assets = []
if archive.is_file():
    # The approved ZIP keeps the four original binary files under branding/themes/.
    # Read only expected members: never extract arbitrary paths from a ZIP.
    with zipfile.ZipFile(archive) as bundled:
        expected = {"branding/themes/" + spec[0] for spec in themes}
        actual = {name for name in bundled.namelist() if name.endswith(".attheme")}
        if actual != expected:
            raise SystemExit("Theme archive has unexpected or missing .attheme members")
        for filename, name, background, incoming, outgoing, checksum in themes:
            entry = bundled.getinfo("branding/themes/" + filename)
            if entry.file_size > 5 * 1024 * 1024:
                raise SystemExit(f"Theme asset is unexpectedly large: {filename}")
            data = bundled.read(entry)
            verified_themes.append(resolve_verified_theme((filename, name, background, incoming, outgoing, checksum), data))
            verified_assets.append((filename, data))
elif all(p.is_file() for p in available):
    for spec, original in zip(themes, available):
        verified_themes.append(resolve_verified_theme(spec, original.read_bytes()))
        verified_assets.append((original.name, original.read_bytes()))
elif any(p.is_file() for p in available):
    raise SystemExit("Incomplete theme bundle: all four .attheme assets are required")
else:
    raise SystemExit("Missing NabdhGram theme ZIP or individual approved .attheme assets")

# Do not register anything until all four resources pass integrity checks.
if len(verified_themes) != 4 or len({spec[0] for spec in verified_themes}) != 4:
    raise SystemExit("Invalid bundled theme inventory")
themes = verified_themes
for filename, data in verified_assets:
    destination = root / "TMessagesProj/src/main/assets" / filename
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_bytes(data)

target = root / "TMessagesProj/src/main/java/org/telegram/ui/ActionBar/Theme.java"
source = target.read_text(encoding="utf-8")
anchor = """        sortThemes();

        ThemeInfo applyingTheme = null;"""
if source.count(anchor) != 1:
    raise SystemExit("Built-in Theme registration anchor changed; inspect upstream before patching")

lines = [
    "        // NabdhGram: bundled original .attheme files with wallpaper bytes intact.",
]
for filename, name, background, incoming, outgoing, sha in themes:
    lines.extend([
        "        themeInfo = new ThemeInfo();",
        f'        themeInfo.name = "{name}";',
        f'        themeInfo.assetName = "{filename}";',
        f"        themeInfo.sortIndex = {THEME_ORDER[filename] - len(THEME_ORDER) - 1};",
        f"        themeInfo.previewBackgroundColor = 0x{background:08X};",
        f"        themeInfo.previewInColor = 0x{incoming:08X};",
        f"        themeInfo.previewOutColor = 0x{outgoing:08X};",
        # Critical: ThemeInfo.isDark() otherwise constructs new File(pathToFile)
        # when isDark is UNKNOWN. Bundled assets have assetName but no pathToFile,
        # so that constructor receives null during palette changes and crashes.
        # The approved four assets' windowBackgroundWhite values were inspected:
        # only nabdh_dark.attheme uses a dark base (#101B24).
        "        themeInfo.isDark = ThemeInfo."
        + ("DARK;" if filename == "nabdh_dark.attheme" else "LIGHT;"),
        "        themes.add(themeInfo);",
        "        themesDict.put(themeInfo.getKey(), themeInfo);",
    ])
source = source.replace(anchor, "\n".join(lines) + "\n\n" + anchor, 1)
day_theme_preference = '            String theme = preferences.getString("theme", null);'
if source.count(day_theme_preference) != 1:
    raise SystemExit("Pinned day theme preference anchor changed")
source = source.replace(day_theme_preference,
    '            String theme = preferences.getString("theme", "NabdhGram • Soft Mint");', 1)
# Defensive support for asset themes: if a future bundled theme doesn't have a
# cached isDark value, it must read its asset rather than constructing File(null).
is_dark_old = """            if (isDark == UNKNOWN) {
                String[] wallpaperLink = new String[1];
                SparseIntArray colors = getThemeFileValues(new File(pathToFile), null, wallpaperLink);
                checkIsDark(colors, this);
            }"""
is_dark_new = """            if (isDark == UNKNOWN) {
                String[] wallpaperLink = new String[1];
                if (assetName != null) {
                    checkIsDark(getThemeFileValues(null, assetName, wallpaperLink), this);
                } else if (pathToFile != null) {
                    checkIsDark(getThemeFileValues(new File(pathToFile), null, wallpaperLink), this);
                } else {
                    // Native/default theme: no backing file to open.
                    // Unknown palettes should never crash on File(null).
                    isDark = previewBackgroundColor != 0
                            && ColorUtils.calculateLuminance(previewBackgroundColor) < .5f
                            ? DARK : LIGHT;
                }
            }"""
if source.count(is_dark_old) != 1:
    raise SystemExit("ThemeInfo.isDark fallback anchor changed")
source = source.replace(is_dark_old, is_dark_new, 1)
# Preserve Telegram's wallpaper-link handling for legacy WLS assets;
# updated bundled WPS JPEG wallpaper bytes remain untouched.
wallpaper_old = "currentColorsNoAccent = getThemeFileValues(null, themeInfo.assetName, null);"
wallpaper_new = "currentColorsNoAccent = getThemeFileValues(null, themeInfo.assetName, wallpaperLink);"
if source.count(wallpaper_old) != 1:
    raise SystemExit("Telegram built-in asset wallpaper parser anchor changed")
source = source.replace(wallpaper_old, wallpaper_new, 1)

import_anchor = '''    public static ThemeInfo applyThemeFile(File file, String themeName, TLRPC.TL_theme theme, boolean temporary) {
        try {'''
if source.count(import_anchor) != 1:
    raise SystemExit("Pinned theme import entry changed")
source = source.replace(import_anchor, '''    private static boolean nabdhCanReadThemeFile(File file) {
        if (file == null || !file.isFile() || file.length() == 0 || file.length() > 20L * 1024 * 1024) {
            return false;
        }
        String[] wallpaperLink = new String[1];
        SparseIntArray colors = getThemeFileValues(file, null, wallpaperLink);
        int offset = colors.get(key_wallpaperFileOffset, -1);
        if (offset < 0) {
            return colors.size() > 1 || !TextUtils.isEmpty(wallpaperLink[0]);
        }
        try (FileInputStream input = new FileInputStream(file)) {
            input.getChannel().position(offset);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(input, null, options);
            return options.outWidth > 0 && options.outHeight > 0
                    && options.outWidth <= 8192 && options.outHeight <= 8192
                    && (long) options.outWidth * options.outHeight <= 24_000_000L;
        } catch (java.io.IOException | RuntimeException ignored) {
            return false;
        }
    }

    public static ThemeInfo applyThemeFile(File file, String themeName, TLRPC.TL_theme theme, boolean temporary) {
        if (!nabdhCanReadThemeFile(file) || themeName == null || themeName.trim().isEmpty()
                || (theme == null && (themeName.indexOf('/') >= 0 || themeName.indexOf((char) 92) >= 0))) {
            return null;
        }
        try {''', 1)

# Bundled themes may supply action-mode icons for an opaque accent bar,
# while Telegram Glass renders a light/dark translucent surface. Normalize
# the palette on load, not the approved theme or embedded wallpaper bytes.
selection_palette_anchor = """        return stringMap;
    }

    public static void createCommonResources(Context context) {"""
if source.count(selection_palette_anchor) != 1:
    raise SystemExit("Pinned theme palette parser changed; inspect before patching")
source = source.replace(selection_palette_anchor, """        nabdhEnsureSelectionContrast(assetName, stringMap);
        return stringMap;
    }

    private static void nabdhEnsureSelectionContrast(String assetName, SparseIntArray colors) {
        // Exact allowlist: official, imported and user-created themes remain native.
        if (!"nabdh_siri_refined.attheme".equals(assetName)
                && !"nabdh_soft_mint.attheme".equals(assetName)
                && !"nabdh_dark.attheme".equals(assetName)
                && !"nabdh_sand.attheme".equals(assetName)) {
            return;
        }
        if (colors.indexOfKey(key_windowBackgroundWhite) < 0) {
            return;
        }
        final int surface = ColorUtils.setAlphaComponent(colors.get(key_windowBackgroundWhite), 255);
        final int glassSurface = ColorUtils.compositeColors(colors.get(key_actionBarDefault, surface), surface);
        int foreground = ColorUtils.setAlphaComponent(colors.get(key_actionBarActionModeDefaultIcon,
                colors.get(key_windowBackgroundWhiteBlackText, Color.BLACK)), 255);
        // A shared palette key feeds native action icons, the close glyph and
        // selected-message count. Keep the original ink if readable.
        if (Math.min(ColorUtils.calculateContrast(foreground, surface),
                ColorUtils.calculateContrast(foreground, glassSurface)) < 4.5) {
            foreground = ColorUtils.setAlphaComponent(colors.get(key_windowBackgroundWhiteBlackText, Color.BLACK), 255);
            if (Math.min(ColorUtils.calculateContrast(foreground, surface),
                    ColorUtils.calculateContrast(foreground, glassSurface)) < 4.5) {
                final double black = Math.min(ColorUtils.calculateContrast(Color.BLACK, surface),
                        ColorUtils.calculateContrast(Color.BLACK, glassSurface));
                final double white = Math.min(ColorUtils.calculateContrast(Color.WHITE, surface),
                        ColorUtils.calculateContrast(Color.WHITE, glassSurface));
                foreground = black >= white ? Color.BLACK : Color.WHITE;
            }
        }
        colors.put(key_actionBarActionModeDefaultIcon, foreground);
        // Preserve the original non-Glass selection surface wherever it has
        // adequate contrast. Only repair an incompatible opaque accent surface.
        final int actionSurface = colors.get(key_actionBarActionModeDefault, surface);
        if (ColorUtils.calculateContrast(foreground,
                ColorUtils.compositeColors(actionSurface, surface)) < 4.5) {
            colors.put(key_actionBarActionModeDefault, surface);
        }
        final int topSurface = colors.get(key_actionBarActionModeDefaultTop,
                colors.get(key_actionBarActionModeDefault, surface));
        if (ColorUtils.calculateContrast(foreground,
                ColorUtils.compositeColors(topSurface, surface)) < 4.5) {
            colors.put(key_actionBarActionModeDefaultTop, surface);
        }
    }

    public static void createCommonResources(Context context) {""", 1)

target.write_text(source, encoding="utf-8")
print("Registered 4 bundled NabdhGram theme assets in native Telegram selector.")


# Enrich ONLY the four owned NabdhGram theme cards. Telegram's other themes
# retain their upstream preview. The original ThemeInfo.name is untouched,
# so native dialogs/details and accessibility retain the full title.
cell = root / "TMessagesProj/src/main/java/org/telegram/ui/Cells/ThemesHorizontalListCell.java"
cell_src = cell.read_text(encoding="utf-8")
def replace_cell(old, new, label):
    global cell_src
    if cell_src.count(old) != 1:
        raise SystemExit("Pinned theme selector changed (" + label + "); refusing unsafe patch")
    cell_src = cell_src.replace(old, new, 1)

# Reuse a single preview paint per mini-card instead of allocating per frame.
replace_cell(
    "        private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);",
    """        private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint nabdhPreviewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);""",
    "cache bundled theme mini-preview paint")

replace_cell(
    """            String text = TextUtils.ellipsize(name, textPaint, maxWidth, TextUtils.TruncateAt.END).toString();
            int width = (int) Math.ceil(textPaint.measureText(text));
            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            canvas.drawText(text, x + (AndroidUtilities.dp(76) - width) / 2, AndroidUtilities.dp(131), textPaint);""",
    """            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            if (themeInfo.assetName != null && themeInfo.assetName.startsWith("nabdh_")) {
                // The complete original name remains in ThemeInfo and native details.
                // Use a readable two-line label only in this 76dp mini-card.
                String cardName = name.startsWith("NabdhGram • ")
                        ? name.substring("NabdhGram • ".length()) : name;
                // Split by measured width, not by the last word: long names
                // such as Gray Avalanche Sand should remain balanced.
                int split = -1;
                float best = Float.MAX_VALUE;
                for (int pos = cardName.indexOf(' '); pos >= 0;
                        pos = cardName.indexOf(' ', pos + 1)) {
                    float a = textPaint.measureText(cardName, 0, pos);
                    float b = textPaint.measureText(cardName, pos + 1, cardName.length());
                    float score = Math.max(a, b);
                    if (score < best) {
                        best = score;
                        split = pos;
                    }
                }
                String first = split > 0 ? cardName.substring(0, split) : cardName;
                String second = split > 0 ? cardName.substring(split + 1) : "";
                first = TextUtils.ellipsize(first, textPaint, maxWidth, TextUtils.TruncateAt.END).toString();
                second = TextUtils.ellipsize(second, textPaint, maxWidth, TextUtils.TruncateAt.END).toString();
                canvas.drawText(first, x + (AndroidUtilities.dp(76) - textPaint.measureText(first)) / 2,
                        AndroidUtilities.dp(127), textPaint);
                canvas.drawText(second, x + (AndroidUtilities.dp(76) - textPaint.measureText(second)) / 2,
                        AndroidUtilities.dp(143), textPaint);
            } else {
                String text = TextUtils.ellipsize(name, textPaint, maxWidth, TextUtils.TruncateAt.END).toString();
                int width = (int) Math.ceil(textPaint.measureText(text));
                canvas.drawText(text, x + (AndroidUtilities.dp(76) - width) / 2, AndroidUtilities.dp(131), textPaint);
            }""",
    "two-line brand theme title")

replace_cell(
    """                inDrawable.setBounds(x + AndroidUtilities.dp(6), AndroidUtilities.dp(22), x + AndroidUtilities.dp(6 + 43), AndroidUtilities.dp(22 + 14));
                inDrawable.draw(canvas);

                outDrawable.setBounds(x + AndroidUtilities.dp(27), AndroidUtilities.dp(41), x + AndroidUtilities.dp(27 + 43), AndroidUtilities.dp(41 + 14));
                outDrawable.draw(canvas);""",
    """                if (themeInfo.assetName != null && themeInfo.assetName.startsWith("nabdh_")) {
                    // Small conversation mockup, rendered using each theme's
                    // real background and incoming/outgoing bubble colors.
                    // No personal messages or screenshots are embedded.
                    int saved = canvas.save();
                    canvas.clipRect(rect);
                    Paint miniPaint = nabdhPreviewPaint;
                    // Match selected theme palette in preview; never hard-code
                    // light-only chrome on Emerald/Dark Glass themes.
                    int previewBackground = blend(oldBackColor, backColor);
                    int previewInk = (Color.red(previewBackground) * 299
                            + Color.green(previewBackground) * 587
                            + Color.blue(previewBackground) * 114) > 150000
                            ? 0xFF33464B : 0xFFF1F6F5;
                    float left = rect.left;
                    float top = rect.top;
                    float dp = AndroidUtilities.density;
                    miniPaint.setColor(blend(oldInColor, inColor));
                    canvas.drawRoundRect(left + 3 * dp, top + 3 * dp,
                            left + 73 * dp, top + 24 * dp, 4 * dp, 4 * dp, miniPaint);
                    miniPaint.setColor(blend(oldOutColor, outColor));
                    canvas.drawCircle(left + 13 * dp, top + 13 * dp, 6 * dp, miniPaint);
                    miniPaint.setColor(previewInk);
                    canvas.drawRoundRect(left + 24 * dp, top + 9 * dp,
                            left + 55 * dp, top + 12 * dp, 2 * dp, 2 * dp, miniPaint);
                    miniPaint.setColor(blend(oldInColor, inColor));
                    canvas.drawRoundRect(left + 5 * dp, top + 30 * dp,
                            left + 56 * dp, top + 49 * dp, 6 * dp, 6 * dp, miniPaint);
                    miniPaint.setColor(previewInk);
                    canvas.drawRoundRect(left + 11 * dp, top + 36 * dp,
                            left + 42 * dp, top + 39 * dp, 2 * dp, 2 * dp, miniPaint);
                    miniPaint.setColor(blend(oldOutColor, outColor));
                    canvas.drawRoundRect(left + 21 * dp, top + 53 * dp,
                            left + 70 * dp, top + 72 * dp, 6 * dp, 6 * dp, miniPaint);
                    miniPaint.setColor(previewInk);
                    canvas.drawRoundRect(left + 28 * dp, top + 59 * dp,
                            left + 61 * dp, top + 62 * dp, 2 * dp, 2 * dp, miniPaint);
                    miniPaint.setColor(blend(oldInColor, inColor));
                    canvas.drawRoundRect(left + 4 * dp, top + 80 * dp,
                            left + 72 * dp, top + 93 * dp, 6 * dp, 6 * dp, miniPaint);
                    miniPaint.setColor(previewInk);
                    canvas.drawRoundRect(left + 10 * dp, top + 85 * dp,
                            left + 48 * dp, top + 88 * dp, 2 * dp, 2 * dp, miniPaint);
                    canvas.restoreToCount(saved);
                } else {
                    inDrawable.setBounds(x + AndroidUtilities.dp(6), AndroidUtilities.dp(22), x + AndroidUtilities.dp(6 + 43), AndroidUtilities.dp(22 + 14));
                    inDrawable.draw(canvas);

                    outDrawable.setBounds(x + AndroidUtilities.dp(27), AndroidUtilities.dp(41), x + AndroidUtilities.dp(27 + 43), AndroidUtilities.dp(41 + 14));
                    outDrawable.draw(canvas);
                }""",
    "mini chat preview")

# V2 gallery: ONLY the four owned assets open a non-destructive preview.
# Other Telegram/third-party themes retain the stock one-tap behavior.
replace_cell(
    """        setOnItemClickListener((view1, position) -> {
            selectTheme(((InnerThemeView) view1).themeInfo, view1);""",
    """        setOnItemClickListener((view1, position) -> {
            Theme.ThemeInfo tapped = ((InnerThemeView) view1).themeInfo;
            if (tapped != null && tapped.assetName != null
                    && tapped.assetName.startsWith("nabdh_")) {
                nabdhPreviewBundledTheme(tapped, view1);
                return; // A preview tap must never silently apply the theme.
            }
            selectTheme(tapped, view1);""",
    "preview owned themes without changing Telegram's native selection")

replace_cell(
    """    public void selectTheme(Theme.ThemeInfo themeInfo) {
        selectTheme(themeInfo, null);
    }""",
    """    // Bundled cards are previewed without changing Telegram theme state.
    // Telegram's stock themeconfig and saveCustomTheme flow remains the only
    // way to apply changes; previous selection is stored as a stable key.
    private void nabdhPreviewBundledTheme(Theme.ThemeInfo selected, View tapped) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        final android.content.Context context = fragment.getParentActivity();
        final boolean arabic = LocaleController.isRTL;
        final android.util.SparseIntArray palette = Theme.getThemeFileValues(null, selected.assetName, null);
        final int background = palette.get(Theme.key_windowBackgroundWhite, selected.getPreviewBackgroundColor());
        final int incoming = palette.get(Theme.key_chat_inBubble, selected.getPreviewInColor());
        final int outgoing = palette.get(Theme.key_chat_outBubble, selected.getPreviewOutColor());
        final int actionBar = palette.get(Theme.key_actionBarDefault, background);
        final boolean night = currentType == ThemeActivity.THEME_TYPE_NIGHT;
        final SharedPreferences prefs = ApplicationLoader.applicationContext
                .getSharedPreferences("nabdh_theme_gallery", Activity.MODE_PRIVATE);
        final String key = night ? "previousNightTheme" : "previousDayTheme";
        final Theme.ThemeInfo active = night ? Theme.getCurrentNightTheme() : Theme.getCurrentTheme();
        final Theme.ThemeInfo previous = Theme.getTheme(prefs.getString(key, ""));
        final int previousAccent = prefs.getInt(key + "_accent", -1);
        // These are Telegram's own stable bundled defaults, not new themes.
        final Theme.ThemeInfo defaultChoice = Theme.getTheme(night ? "Night" : "Blue");
        android.widget.LinearLayout content = new android.widget.LinearLayout(context);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10),
                AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        content.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        final int foreground = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int dim = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);

        // Colors AND wallpaper both come from the verified bundled .attheme.
        // No temporary theme changes are made when opening a preview.
        android.widget.LinearLayout mock = new android.widget.LinearLayout(context);
        mock.setOrientation(android.widget.LinearLayout.VERTICAL);
        mock.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setColor(background);
        surface.setCornerRadius(AndroidUtilities.dp(16));
        mock.setBackground(surface);
        android.widget.LinearLayout.LayoutParams block =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        block.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        content.addView(mock, block);

        android.widget.TextView chatTitle = new android.widget.TextView(context);
        chatTitle.setText(arabic ? "المحادثات  •  معاينة" : "Chats  •  Preview");
        chatTitle.setTextSize(14);
        chatTitle.setBackgroundColor(actionBar);
        chatTitle.setTextColor(palette.get(Theme.key_actionBarDefaultTitle, nabdhThemePreviewInk(actionBar)));
        chatTitle.setGravity(arabic ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        chatTitle.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(5),
                AndroidUtilities.dp(9), AndroidUtilities.dp(12));
        mock.addView(chatTitle);

        android.widget.TextView row = new android.widget.TextView(context);
        row.setText(arabic ? "◉  محادثة تجريبية\\n      آخر رسالة" : "◉  Sample conversation\\n      Last message");
        row.setTextSize(13);
        row.setTextColor(nabdhThemePreviewInk(incoming));
        row.setGravity(arabic ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
        card.setColor(incoming);
        card.setCornerRadius(AndroidUtilities.dp(13));
        row.setBackground(card);
        mock.addView(row, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        android.widget.TextView received = new android.widget.TextView(context);
        received.setText(arabic ? "رسالة واردة" : "Incoming message");
        received.setTextSize(13);
        received.setTextColor(palette.get(Theme.key_chat_messageTextIn, nabdhThemePreviewInk(incoming)));
        received.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        android.graphics.drawable.GradientDrawable receiveBg = new android.graphics.drawable.GradientDrawable();
        receiveBg.setColor(incoming);
        receiveBg.setCornerRadius(AndroidUtilities.dp(13));
        received.setBackground(receiveBg);
        android.widget.LinearLayout.LayoutParams receivedParams =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        receivedParams.gravity = arabic ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT;
        receivedParams.setMargins(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(4));
        mock.addView(received, receivedParams);

        android.widget.TextView sent = new android.widget.TextView(context);
        sent.setText(arabic ? "رسالة صادرة ✓✓" : "Outgoing message ✓✓");
        sent.setTextSize(13);
        sent.setTextColor(palette.get(Theme.key_chat_messageTextOut, nabdhThemePreviewInk(outgoing)));
        sent.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        android.graphics.drawable.GradientDrawable sendBg = new android.graphics.drawable.GradientDrawable();
        sendBg.setColor(outgoing);
        sendBg.setCornerRadius(AndroidUtilities.dp(13));
        sent.setBackground(sendBg);
        android.widget.LinearLayout.LayoutParams sentParams =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        sentParams.gravity = arabic ? android.view.Gravity.LEFT : android.view.Gravity.RIGHT;
        sentParams.setMargins(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(12));
        mock.addView(sent, sentParams);

        android.widget.TextView settings = new android.widget.TextView(context);
        settings.setText(arabic ? "⚙  الإعدادات    •    الملف الشخصي" :
                "⚙  Settings    •    Profile");
        settings.setBackgroundColor(background);
        settings.setTextColor(palette.get(Theme.key_windowBackgroundWhiteBlackText, nabdhThemePreviewInk(background)));
        settings.setGravity(arabic ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        settings.setTextSize(13);
        settings.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(9),
                AndroidUtilities.dp(10), AndroidUtilities.dp(9));
        mock.addView(settings);
        android.widget.TextView hint = new android.widget.TextView(context);
        hint.setText(arabic ? "معاينة ألوان الثيم" : "Theme color preview");
        hint.setTextColor(dim);
        hint.setTextSize(12);
        content.addView(hint);

        // A separate personal copy is imported under a unique filename by
        // Telegram. No writes ever target the bundled theme assets.
        android.widget.TextView copyHint = new android.widget.TextView(context);
        copyHint.setText(arabic
                ? "النسخة الشخصية ملف مستقل قابل للتحرير؛ إنشاؤها يطبّقها."
                : "A personal copy is an independent editable file; creating it applies it.");
        copyHint.setTextColor(dim);
        copyHint.setTextSize(12);
        copyHint.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        if (!night) content.addView(copyHint);
        final org.telegram.ui.ActionBar.AlertDialog[] shown =
                new org.telegram.ui.ActionBar.AlertDialog[1];
        if (previous != null && previous != active
                && (previous.pathToFile == null || new java.io.File(previous.pathToFile).isFile())) {
            android.widget.TextView restore = new android.widget.TextView(context);
            restore.setText(arabic ? "↶ الرجوع إلى الثيم السابق" : "↶ Restore previous theme");
            restore.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            restore.setTextSize(14);
            restore.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(12), AndroidUtilities.dp(12));
            content.addView(restore);
            restore.setOnClickListener(v -> {
                if (shown[0] != null) shown[0].dismiss();
                Theme.ThemeInfo before = night ? Theme.getCurrentNightTheme() : Theme.getCurrentTheme();
                if (before != null && before != previous) {
                    nabdhRememberTheme(prefs, key, before);
                }
                if (previousAccent >= 0 && previous.themeAccentsMap != null
                        && previous.themeAccentsMap.get(previousAccent) != null) {
                    previous.setCurrentAccentId(previousAccent);
                }
                selectTheme(previous, null);
                if (night) Theme.saveAutoNightThemeConfig();
            });
        }
        if (defaultChoice != null && defaultChoice != active) {
            android.widget.TextView reset = new android.widget.TextView(context);
            reset.setText(arabic ? "استعادة ثيم Telegram الافتراضي" :
                    "Restore Telegram default theme");
            reset.setTextSize(14);
            reset.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            reset.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(12), AndroidUtilities.dp(12));
            content.addView(reset);
            reset.setOnClickListener(v -> {
                Theme.ThemeInfo before = night
                        ? Theme.getCurrentNightTheme() : Theme.getCurrentTheme();
                if (before != null && before != defaultChoice) {
                    nabdhRememberTheme(prefs, key, before);
                }
                if (shown[0] != null) shown[0].dismiss();
                selectTheme(defaultChoice, null);
                if (night) Theme.saveAutoNightThemeConfig();
            });
        }
        // Preview remains outside the scrolling controls.
        content.removeView(mock);
        android.widget.LinearLayout fixed = new android.widget.LinearLayout(context);
        fixed.setOrientation(android.widget.LinearLayout.VERTICAL);
        fixed.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        fixed.addView(mock, block);
        android.widget.ScrollView scrolling = new android.widget.ScrollView(context);
        scrolling.setFillViewport(false);
        scrolling.addView(content);
        fixed.addView(scrolling, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        int maxHeight = context.getResources().getDisplayMetrics().heightPixels * 65 / 100;
        fixed.setMinimumHeight(Math.min(maxHeight, AndroidUtilities.dp(460)));
        if (maxHeight < AndroidUtilities.dp(340)
                || context.getResources().getConfiguration().fontScale >= 1.3f) {
            // Keep actions reachable when the preview itself needs more room.
            fixed.removeView(mock);
            content.addView(mock, 0, block);
        }
        org.telegram.ui.ActionBar.AlertDialog.Builder dialog =
                new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                        .setTitle(selected.name)
                        .setView(fixed)
                        .setPositiveButton(arabic ? "تطبيق" : "Apply", (d, which) -> {
                            Theme.ThemeInfo before = night ?
                                    Theme.getCurrentNightTheme() : Theme.getCurrentTheme();
                            if (before != null && before != selected) {
                                nabdhRememberTheme(prefs, key, before);
                            }
                            selectTheme(selected, tapped); // Native commit + instant update.
                            if (night) Theme.saveAutoNightThemeConfig();
                        }).setNegativeButton(arabic ? "إغلاق" : "Close", null);
        // Telegram's theme editor imports into the day slot. Keep the clone
        // action in the main gallery so a night selection never edits the day theme.
        if (!night) {
            dialog.setNeutralButton(arabic ? "نسخة شخصية" : "Personal copy",
                                (d, which) -> {
                                    // Prompt before importing; cancellation changes nothing.
                                    android.widget.EditText name = new android.widget.EditText(context);
                                    name.setSingleLine(true);
                                    name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                                    name.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
                                    name.setBackground(Theme.createEditTextDrawable(context, true));
                                    name.setHint(arabic ? "اسم الثيم" : "Theme name");
                                    name.setFilters(new android.text.InputFilter[]{
                                            new android.text.InputFilter.LengthFilter(60)});
                                    android.widget.LinearLayout nameBox = new android.widget.LinearLayout(context);
                                    nameBox.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
                                    name.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                                    nameBox.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8),
                                            AndroidUtilities.dp(20), AndroidUtilities.dp(8));
                                    nameBox.addView(name, new android.widget.LinearLayout.LayoutParams(
                                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                                    org.telegram.ui.ActionBar.AlertDialog naming =
                                            new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                                            .setTitle(arabic ? "تسمية النسخة الشخصية" : "Name personal copy")
                                            .setView(nameBox)
                                            .setNegativeButton(arabic ? "إلغاء" : "Cancel", null)
                                            .setPositiveButton(arabic ? "إنشاء" : "Create", null)
                                            .create();
                                    naming.show();
                                    naming.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                                                .setOnClickListener(button -> {
                                            String chosen = name.getText().toString().trim();
                                            if (chosen.isEmpty() || chosen.equals(".") || chosen.equals("..")
                                                    || chosen.indexOf('/') >= 0 || chosen.indexOf((char) 92) >= 0
                                                    || nabdhInvalidThemeName(chosen)) {
                                                name.setError(arabic ? "أدخل اسماً صالحاً" : "Enter a valid name");
                                                return;
                                            }
                                            String copyName = chosen + ".attheme";
                                            if (Theme.getTheme(chosen) != null || Theme.getTheme(copyName) != null
                                                    || new java.io.File(context.getFilesDir(), copyName).exists()) {
                                                name.setError(arabic ? "الاسم مستخدم" : "Name already exists");
                                                return;
                                            }
                                            Theme.ThemeInfo before = Theme.getCurrentTheme();
                                            Theme.ThemeInfo copy = Theme.applyThemeFile(
                                                    Theme.getAssetFile(selected.assetName), copyName, null, false);
                                            if (copy == null) {
                                                name.setError(arabic ? "تعذر إنشاء النسخة" : "Could not create copy");
                                                return;
                                            }
                                            if (before != null) nabdhRememberTheme(prefs, key, before);
                                            naming.dismiss();
                                            if (fragment.getParentActivity() != null) {
                                                new org.telegram.ui.Components.ThemeEditorView()
                                                        .show(fragment.getParentActivity(), copy);
                                            }
                                        });
                                    name.requestFocus();
                                });
        }
        shown[0] = dialog.create();
        fragment.showDialog(shown[0]);
        final android.content.Context application = context.getApplicationContext();
        final java.lang.ref.WeakReference<android.widget.LinearLayout> previewRef =
                new java.lang.ref.WeakReference<>(mock);
        final java.lang.ref.WeakReference<android.widget.TextView> hintRef =
                new java.lang.ref.WeakReference<>(hint);
        Utilities.globalQueue.postRunnable(() -> {
            android.graphics.Bitmap wallpaper = nabdhBundledWallpaper(application, selected);
            if (wallpaper == null) return;
            AndroidUtilities.runOnUIThread(() -> {
                android.widget.LinearLayout preview = previewRef.get();
                android.widget.TextView description = hintRef.get();
                if (preview == null || !preview.isAttachedToWindow()) return;
                android.graphics.drawable.BitmapDrawable actual =
                        new android.graphics.drawable.BitmapDrawable(preview.getResources(), wallpaper);
                actual.setGravity(android.view.Gravity.FILL);
                preview.setBackground(actual);
                preview.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View view, android.graphics.Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                                AndroidUtilities.dp(16));
                    }
                });
                preview.setClipToOutline(true);
                if (description != null) {
                    description.setText(arabic ? "الخلفية الأصلية وألوان الثيم" : "Original wallpaper and theme colors");
                }
            });
        });
    }

    private static void nabdhRememberTheme(SharedPreferences prefs, String key, Theme.ThemeInfo theme) {
        prefs.edit().putString(key, theme.getKey())
                .putInt(key + "_accent", theme.currentAccentId).apply();
    }

    private static boolean nabdhInvalidThemeName(String name) {
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) return true;
        }
        return false;
    }

    private static final android.util.LruCache<String, android.graphics.Bitmap> nabdhPreviewCache =
            new android.util.LruCache<String, android.graphics.Bitmap>(4 * 1024 * 1024) {
                @Override protected int sizeOf(String name, android.graphics.Bitmap bitmap) {
                    return bitmap.getAllocationByteCount();
                }
            };

    private static android.graphics.Bitmap nabdhBundledWallpaper(
            android.content.Context context, Theme.ThemeInfo theme) {
        if (theme.assetName == null || !theme.assetName.startsWith("nabdh_")) {
            return null;
        }
        android.graphics.Bitmap cached = nabdhPreviewCache.get(theme.assetName);
        if (cached != null) return cached;
        // Bundled files are verified during the overlay step (max 5 MiB).
        // Keep the same limit here to protect memory on lower-end phones.
        try (java.io.InputStream input = context.getAssets().open(theme.assetName);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] chunk = new byte[8192];
            int count, total = 0;
            while ((count = input.read(chunk)) != -1) {
                total += count;
                if (total > 5 * 1024 * 1024) return null;
                output.write(chunk, 0, count);
            }
            byte[] data = output.toByteArray();
            for (int i = 0; i + 7 < data.length; i++) {
                if (data[i] == 'W' && data[i + 1] == 'P'
                        && data[i + 2] == 'S' && data[i + 3] == 10
                        && (data[i + 4] & 255) == 255
                        && (data[i + 5] & 255) == 216) {
                    int start = i + 4, length = data.length - start;
                    android.graphics.BitmapFactory.Options options =
                            new android.graphics.BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeByteArray(data, start,
                            length, options);
                    if (options.outWidth <= 0 || options.outHeight <= 0) return null;
                    options.inJustDecodeBounds = false;
                    options.inSampleSize = 1;
                    while (options.outWidth / options.inSampleSize > 720
                            || options.outHeight / options.inSampleSize > 960) {
                        options.inSampleSize *= 2;
                    }
                    android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeByteArray(
                            data, start, length, options);
                    if (bitmap != null) nabdhPreviewCache.put(theme.assetName, bitmap);
                    return bitmap;
                }
            }
        } catch (Exception ignored) {
            // A malformed or absent embedded wallpaper must not break selection.
        }
        return null;
    }

    private static int nabdhThemePreviewInk(int color) {
        final int luminance = (Color.red(color) * 299
                + Color.green(color) * 587 + Color.blue(color) * 114);
        return luminance > 150000 ? 0xFF26343C : 0xFFF6FAFA;
    }

    public void selectTheme(Theme.ThemeInfo themeInfo) {
        selectTheme(themeInfo, null);
    }""",
    "bundled four-theme preview with deliberate apply and previous-theme restore")

cell.write_text(cell_src, encoding="utf-8")
print("PASS: NabdhGram theme cards show mini chats and readable two-line labels")


# Use an app-owned key so downloaded Telegram language packs cannot restore
# the original Dubai sample. Preserve existing translations where available.
import re
city_pairs = (
    ("Дубае", "Маскате"), ("Дубая", "Маската"), ("Дубай", "Маскат"),
    ("Дубаї", "Маскаті"), ("Дубаю", "Маскату"), ("Дубай", "Маскат"),
    ("دبئی", "مسقط"), ("دُبَيّ", "مسقط"), ("دبي", "مسقط"), ("دبی", "مسقط"),
    ("दुबई", "मस्कट"), ("দুবাই", "মাস্কাট"), ("دوبۍ", "مسقط"),
    ("杜拜", "馬斯喀特"), ("迪拜", "马斯喀特"), ("ドバイ", "マスカット"),
    ("두바이", "무스카트"), ("ดูไบ", "มัสกัต"), ("ဒူဘိုင်း", "မတ်စ်ကတ်"),
    ("Ντουμπάι", "Μουσκάτ"), ("דובאי", "מוסקט"), ("Դուբայում", "Մասկատում"),
    ("დუბაიში", "მასკატში"), ("Дубайд", "Маскатад"),
    ("Dubaiju", "Maskatu"), ("Dubaijā", "Maskatā"), ("Dubaï", "Mascate"),
    ("Dubái", "Mascate"), ("Dubaj", "Maskat"), ("Dubai", "Muscat"),
)
res_dir = root / "TMessagesProj/src/main/res"
pattern = re.compile(r'<string\s+name="FontSizePreviewLine2"[^>]*>(.*?)</string>', re.S)
count = 0
for directory in sorted(res_dir.glob("values*")):
    strings = directory / "strings.xml"
    if not strings.is_file():
        continue
    match = pattern.search(strings.read_text(encoding="utf-8"))
    if not match:
        continue
    # Decode XML entities first, then serialize Android string syntax once.
    # AAPT interprets apostrophes even when originally written as &apos;.
    import xml.etree.ElementTree as ET
    from xml.sax.saxutils import escape
    original = ET.fromstring("<string>" + match.group(1) + "</string>").text or ""
    localized = original
    for old, new in city_pairs:
        localized = localized.replace(old, new)
    if directory.name == "values":
        localized = "It's morning here in Muscat 😎"
    elif directory.name == "values-ar":
        localized = "الوقت صباح هنا في مسقط 😎"
    elif localized == original:
        localized = "It's morning here in Muscat 😎"
        print("Muscat preview fallback:", directory.name)
    # Preserve valid upstream Android escapes; normalize only quotes that
    # are not already escaped. XML escaping is a separate final step.
    localized = re.sub(r"(?<!\\)['\"]", lambda m: "\\" + m.group(0), localized)
    serialized = escape(localized)
    output = directory / "nabdh_muscat_preview.xml"
    xml = '<resources>\n    <string name="NabdhMuscatPreviewLine2">' + serialized + '</string>\n</resources>\n'
    assert ET.fromstring(xml).find("string").text == localized
    output.write_text(xml, encoding="utf-8")
    count += 1
assert (res_dir / "values/nabdh_muscat_preview.xml").is_file()
assert (res_dir / "values-ar/nabdh_muscat_preview.xml").is_file()
preview_cell = root / "TMessagesProj/src/main/java/org/telegram/ui/Cells/ThemePreviewMessagesCell.java"
preview_source = preview_cell.read_text(encoding="utf-8")
old = "LocaleController.getString(R.string.FontSizePreviewLine2)"
if preview_source.count(old) != 1:
    raise SystemExit("Font preview localization anchor changed")
preview_cell.write_text(preview_source.replace(old,
    "nabdhMuscatPreviewLine()", 1), encoding="utf-8")
# Resolve the actual in-app locale, not the device configuration. Use a
# configuration-scoped resource lookup rather than changing global resources.
preview_source = preview_cell.read_text(encoding="utf-8")
class_end = preview_source.rfind("}")
if class_end < 0:
    raise SystemExit("Preview class end missing")
# Generate a Java replacement table from the same reviewed locale spellings.
import json
java_pairs = ", ".join("{" + json.dumps(a, ensure_ascii=False) + ", " +
                       json.dumps(b, ensure_ascii=False) + "}" for a, b in city_pairs)
helper = """
    private String nabdhMuscatPreviewLine() {
        // The native sample already resolves the selected Telegram language,
        // including downloaded packs. Replace only its city, not its grammar.
        java.util.Locale locale = LocaleController.getInstance().getCurrentLocale();
        if (locale == null) locale = java.util.Locale.ENGLISH;
        if ("ar".equals(locale.getLanguage())) {
            return "الوقت صباح هنا في مسقط 😎";
        }
        String nativeSample = LocaleController.getString(R.string.FontSizePreviewLine2);
        if (nativeSample != null && nativeSample.contains("دبي")) {
            return nativeSample.replace("دبي", "مسقط");
        }
        if (nativeSample != null) {
            for (String[] pair : new String[][] {""" + java_pairs + """}) {
                if (nativeSample.contains(pair[0])) {
                    return nativeSample.replace(pair[0], pair[1]);
                }
            }
        }
        android.content.res.Configuration configuration =
                new android.content.res.Configuration(getContext().getResources().getConfiguration());
        configuration.setLocale(locale);
        return getContext().createConfigurationContext(configuration)
                .getString(R.string.NabdhMuscatPreviewLine2);
    }
"""
preview_cell.write_text(preview_source[:class_end] + helper +
                        preview_source[class_end:], encoding="utf-8")
print("PASS: Muscat preview resource variants:", count)
