#!/usr/bin/env python3
"""Route Telegram's bundled Roboto font requests through the selected NabdhGram font.

The change is intentionally limited to AndroidUtilities.getTypeface; Android
system fonts and special-purpose typefaces remain untouched.
"""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-glass-global-font.py TELEGRAM_SOURCE")
p = Path(sys.argv[1]) / "TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java"
s = p.read_text(encoding="utf-8")
bold_anchor = "    public static Typeface bold() {\n"
if s.count(bold_anchor) != 1:
    raise SystemExit("AndroidUtilities.bold anchor changed")
bold_replacement = """    public static Typeface bold() {
        // A saved custom font must take priority over Android's cached
        // mediumTypeface. This also refreshes headings when users switch fonts.
        if (ApplicationLoader.applicationContext != null) {
            String selectedFamily = ApplicationLoader.applicationContext
                    .getSharedPreferences("nabdhgram_appearance", Context.MODE_PRIVATE)
                    .getString("font_family", "noto-sans");
            if (!"system-default".equals(selectedFamily)) {
                Typeface chosenBold = getTypeface(TYPEFACE_ROBOTO_MEDIUM);
                if (chosenBold != null) {
                    return chosenBold;
                }
            }
        }
"""
s = s.replace(bold_anchor, bold_replacement, 1)
anchor = "    public static Typeface getTypeface(String assetPath) {\n"
if s.count(anchor) != 1:
    raise SystemExit("AndroidUtilities.getTypeface anchor changed")
replacement = """    private static final java.util.HashMap<String, Typeface> nabdhFontCache = new java.util.HashMap<>();

    public static Typeface getTypeface(String assetPath) {
        // NabdhGram: honor the persisted font choice for Telegram's Roboto
        // text assets. Leave monospace, icon and other specialty fonts alone.
        if (assetPath != null && (assetPath.equals("fonts/rmedium.ttf")
                || assetPath.equals("fonts/rregular.ttf")
                || assetPath.equals("fonts/rextrabold.ttf")
                || assetPath.equals("fonts/rmediumitalic.ttf"))) {
            if (ApplicationLoader.applicationContext != null) {
                String family = ApplicationLoader.applicationContext
                        .getSharedPreferences("nabdhgram_appearance", Context.MODE_PRIVATE)
                        .getString("font_family", "noto-sans");
                // Old DejaVu selection must not survive app upgrades.
                if ("dejavu-sans-condensed".equals(family)) {
                    family = "system-default";
                    ApplicationLoader.applicationContext
                            .getSharedPreferences("nabdhgram_appearance", Context.MODE_PRIVATE)
                            .edit().putString("font_family", family).apply();
                }
                boolean userBold = ApplicationLoader.applicationContext
                        .getSharedPreferences("nabdhgram_appearance", Context.MODE_PRIVATE)
                        .getBoolean("font_bold", false);
                // Preserve the semantic medium/extrabold weight for headings;
                // the explicit Bold preference may additionally embolden body.
                boolean nativeHeading = assetPath.equals("fonts/rmedium.ttf")
                        || assetPath.equals("fonts/rextrabold.ttf")
                        || assetPath.equals("fonts/rmediumitalic.ttf");
                boolean bold = userBold || nativeHeading;
                boolean italic = assetPath.contains("italic");
                String cacheKey = assetPath + ":" + family + ":" + bold + ":" + italic;
                if ("imported".equals(family)) {
                    Typeface imported = NabdhImportedFont.get(ApplicationLoader.applicationContext);
                    if (imported != null) {
                        return Typeface.create(imported, (bold ? Typeface.BOLD : Typeface.NORMAL)
                                | (italic ? Typeface.ITALIC : Typeface.NORMAL));
                    }
                }
                // A reset to Device default must use Telegram's ORIGINAL
                // bundled font loader, not replace all bold headings with
                // Typeface.DEFAULT or a stale cached custom family.
                if (!"system-default".equals(family) || userBold) {
                synchronized (nabdhFontCache) {
                    Typeface cached = nabdhFontCache.get(cacheKey);
                    if (cached != null) {
                        return cached;
                    }
                    Typeface selected = null;
                    if ("system-default".equals(family)) {
                        selected = Typeface.create(Typeface.DEFAULT,
                                (bold ? Typeface.BOLD : Typeface.NORMAL)
                                | (italic ? Typeface.ITALIC : Typeface.NORMAL));
                    } else if ("sans-serif".equals(family) || "serif".equals(family)) {
                        // Historical saved sans-serif choice still renders
                        // until Appearance migrates it to the device default.
                        // The redundant option is no longer in the menu.
                        selected = Typeface.create(family,
                                (bold ? Typeface.BOLD : Typeface.NORMAL)
                                | (italic ? Typeface.ITALIC : Typeface.NORMAL));
                    } else if ("noto-sans".equals(family)) {
                        // Android 10+: Noto Sans -> Noto Sans Arabic -> device
                        // fallback, including emoji/CJK and other scripts.
                        // Older Android: preserve native system glyph fallback.
                        selected = NabdhNotoFallback.create(
                                ApplicationLoader.applicationContext, bold, italic);
                    } else if ("noto-sans-arabic".equals(family)) {
                        selected = NabdhNotoFallback.createArabic(
                                ApplicationLoader.applicationContext, bold, italic);
                    } else if ("readex-pro".equals(family) || "vazirmatn".equals(family)
                            || "tajawal".equals(family)
                            || "rubik".equals(family) || "alyamama".equals(family)) {
                        String fontFile = "vazirmatn".equals(family) ? "Vazirmatn.ttf"
                                : "tajawal".equals(family) ? "Tajawal.ttf"
                                : "rubik".equals(family) ? "Rubik.ttf"
                                : "alyamama".equals(family) ? "Alyamama.ttf" : "ReadexPro.ttf";
                        Typeface bundled = getTypeface("fonts/" + fontFile);
                        if (bundled != null) {
                            selected = Typeface.create(bundled,
                                    (bold ? Typeface.BOLD : Typeface.NORMAL)
                                    | (italic ? Typeface.ITALIC : Typeface.NORMAL));
                        }
                    }
                    if (selected != null) {
                        nabdhFontCache.put(cacheKey, selected);
                        return selected;
                    }
                }
                }
            }
        }
"""
s=s.replace(anchor,replacement,1)
p.write_text(s,encoding="utf-8")
helper = Path(__file__).resolve().parents[1] / "overlay/java/NabdhNotoFallback.java"
target = p.parent / "NabdhNotoFallback.java"
if target.exists():
    raise SystemExit("Noto fallback class already exists; refusing overwrite")
if not helper.is_file():
    raise SystemExit("Noto fallback source file missing")
target.write_bytes(helper.read_bytes())
(p.parent / "NabdhImportedFont.java").write_bytes(helper.with_name("NabdhImportedFont.java").read_bytes())
print("NabdhGram font selection wired into Telegram bundled text typefaces.")
