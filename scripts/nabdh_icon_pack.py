#!/usr/bin/env python3
"""Generate complete first-party icon families and their central Android registry."""
from pathlib import Path
import re
import tempfile
import xml.etree.ElementTree as ET

ICON_INVENTORY = (
    ("settings_privacy", "shield"),
    ("settings_devices", "privacy"),
    ("settings_folders", "productivity"),
    ("settings_language", "language"),
    ("settings_data", "network"),
    ("settings_features", "ai"),
    ("nabdh_tool_browser", "browser"),
    ("nabdh_tool_camera", "camera"),
    ("nabdh_tool_feed", "feed"),
    ("nabdh_tool_lock", "lock"),
    ("nabdh_tool_swipe", "swipe"),
    ("settings_chat", "appearance"),
    ("nabdh_alt_browser", "feature_browser"),
    ("nabdh_alt_shield", "feature_shield"),
    ("nabdh_alt_privacy", "feature_privacy"),
    ("nabdh_alt_productivity", "feature_productivity"),
    ("nabdh_alt_lock", "feature_lock"),
    ("nabdh_alt_ai", "feature_ai"),
    ("nabdh_alt_feed", "feature_feed"),
    ("nabdh_alt_language", "feature_language"),
    ("nabdh_alt_network", "feature_network"),
)
PACKS = ("alt", "linear", "pulse_glass")
NS = "{http://schemas.android.com/apk/res/android}"
AAPT = "{http://schemas.android.com/aapt}"

def install_icons(root):
    vectors = {
        # Original filled + stroke artwork; no external/restricted icon pack assets.
        "shield": ("M12,2 L21,6 L20,14 L12,22 L4,14 L3,6 Z", "M8,12 L11,15 L16,9"),
        "privacy": ("M12,3 C7,3 4,6 4,11 L4,17 L8,21 L16,21 L20,17 L20,11 C20,6 17,3 12,3 Z", "M9,12 L12,15 L16,10"),
        "productivity": ("M3,5 L10,5 L12,8 L21,8 L21,20 L3,20 Z", "M6,12 L18,12 M6,16 L15,16"),
        "language": ("M4,4 L20,4 L20,20 L4,20 Z", "M7,9 L17,9 M12,6 L12,18 M8,15 L16,15"),
        "network": ("M3,5 C8,2 16,2 21,5 L21,19 C16,22 8,22 3,19 Z", "M6,10 L18,10 M6,14 L18,14 M12,6 L12,18"),
        "ai": ("M12,2 L17,5 L20,10 L20,15 L16,20 L8,20 L4,15 L4,10 L7,5 Z", "M9,10 L15,10 M9,14 L15,14"),
        "browser": ("M12,2 C6,2 2,6 2,12 C2,18 6,22 12,22 C18,22 22,18 22,12 C22,6 18,2 12,2 Z", "M3,12 L21,12 M12,3 L12,21 M6,6 L18,18"),
        "camera": ("M4,7 L7,7 L9,4 L15,4 L17,7 L20,7 L20,20 L4,20 Z", "M8,13 C8,7 16,7 16,13 C16,19 8,19 8,13 Z"),
        "feed": ("M5,3 L19,3 L19,21 L5,21 Z", "M8,7 L16,7 M8,11 L16,11 M8,15 L16,15"),
        "lock": ("M5,11 L19,11 L19,21 L5,21 Z", "M8,11 L8,8 C8,1 16,1 16,8 L16,11 M12,14 L12,18"),
        "swipe": ("M3,9 L20,9 L16,5 M20,9 L16,13", "M21,16 L4,16 L8,12 M4,16 L8,20"),
    }
    vectors.update({
        "appearance": [
            "M3,5 Q3,3 5,3 L19,3 Q21,3 21,5 L21,15 Q21,17 19,17 L9,17 L4,21 L4,17 Q3,17 3,15 Z",
            "M7,8 L17,8 M7,12 L14,12"
        ],
        "feature_browser": [
            "M12,2 A10,10 0 1,0 12,22 A10,10 0 1,0 12,2 Z",
            "M3,12 L21,12 M12,2 Q4,12 12,22 Q20,12 12,2"
        ],
        "feature_shield": [
            "M12,2 L21,6 L20,13 Q19,18 12,22 Q5,18 4,13 L3,6 Z",
            "M12,6 L12,17 M8,11.5 L16,11.5"
        ],
        "feature_privacy": [
            "M3,12 Q12,2 21,12 Q12,22 3,12 Z",
            "M12,8 A4,4 0 1,0 12,16 A4,4 0 1,0 12,8 Z M4,20 L20,4"
        ],
        "feature_productivity": [
            "M3,5 L10,5 L12,8 L21,8 L21,20 L3,20 Z",
            "M7,12 L17,12 M7,16 L14,16"
        ],
        "feature_lock": [
            "M5,11 L19,11 L19,21 L5,21 Z",
            "M8,11 L8,7 A4,4 0 0,1 16,7 L16,11 M12,14 L12,18"
        ],
        "feature_ai": [
            "M12,2 L20,7 L20,17 L12,22 L4,17 L4,7 Z",
            "M8,10 L16,10 M8,14 L16,14 M12,7 L12,17"
        ],
        "feature_feed": [
            "M4,3 L20,3 L20,21 L4,21 Z",
            "M7,7 L11,7 L11,11 L7,11 Z M14,7 L17,7 M14,11 L17,11 M7,16 L17,16"
        ],
        "feature_language": [
            "M3,4 L21,4 L21,20 L3,20 Z",
            "M6,9 L13,9 M9.5,6 L9.5,15 M6,13 L13,16 M15,17 L18,11 L21,17"
        ],
        "feature_network": [
            "M5,3 L19,3 Q21,3 21,5 L21,19 Q21,21 19,21 L5,21 Q3,21 3,19 L3,5 Q3,3 5,3 Z",
            "M7,17 L7,13 M12,17 L12,9 M17,17 L17,6"
        ]
    })
    drawables = root / "TMessagesProj/src/main/res/drawable"
    for name, (filled, stroke) in vectors.items():
        file = drawables / ("nabdh_alt_" + name + ".xml")
        if file.exists():
            raise SystemExit("Appearance vector conflict: " + str(file))
        file.write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
            'android:width="24dp" android:height="24dp" '
            'android:viewportWidth="24" android:viewportHeight="24">\n'
            '  <path android:pathData="' + filled + '" '
            'android:fillColor="#FFFFFFFF" android:fillAlpha="0.22" '
            'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.2" '
            'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
            '  <path android:pathData="' + stroke + '" '
            'android:fillColor="@android:color/transparent" '
            'android:strokeColor="#FFFFFFFF" android:strokeWidth="1.8" '
            'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
            '</vector>\n', encoding="utf-8")
    
    # The linear set shares the same complete glyph inventory.
    # with distinctly rendered strokes. Vectors tint to the current Glass theme
    # through NabdhCompactSettings, so they add only a few kilobytes to the APK.
    for style, fill_alpha, outer_width, detail_width in (
        ("linear", "0.00", "1.65", "1.55"),   # airy rounded single-line glyphs
    ):
        for name, (shape, detail) in vectors.items():
            file = drawables / ("nabdh_" + style + "_" + name + ".xml")
            if file.exists():
                raise SystemExit("Appearance style conflict: " + str(file))
            file.write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
                'android:width="24dp" android:height="24dp" '
                'android:viewportWidth="24" android:viewportHeight="24">\n'
                '  <path android:pathData="' + shape + '" '
                'android:fillColor="#FFFFFFFF" android:fillAlpha="' + fill_alpha + '" '
                'android:strokeColor="#FFFFFFFF" android:strokeWidth="' + outer_width + '" '
                'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
                '  <path android:pathData="' + detail + '" '
                'android:fillColor="@android:color/transparent" '
                'android:strokeColor="#FFFFFFFF" android:strokeWidth="' + detail_width + '" '
                'android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
                '</vector>\n', encoding="utf-8")
    
    # Nabdh Glass: only the functional glyph, with no backing tile, surrounding
    # frame, pulse ribbon or ornament. Real gradients on API 24+; API 23 gets
    # a lightweight two-tone vector fallback. Stable resource IDs keep upgrades safe.
    glass_glyphs = {
        "shield": [("fill", "M12,2.5 L21,6 L20,13 Q19,18 12,22 Q5,18 4,13 L3,6 Z", 0),
                   ("detail", "M7.8,12 L10.7,15 L16.5,8.8", 2.0)],
        "privacy": [("stroke", "M2.8,12 Q12,1.2 21.2,12 Q12,22.8 2.8,12 Z", 2.7),
                    ("fill", "M12,8 A4,4 0 1,0 12,16 A4,4 0 1,0 12,8 Z", 0),
                    ("detail", "M4,20 L20,4", 1.8)],
        "productivity": [("fill", "M5.5,2.5 L15,2.5 L20,7.5 L20,19.5 Q20,21 18.5,21 L5.5,21 Q4,21 4,19.5 L4,4 Q4,2.5 5.5,2.5 Z", 0),
                         ("detail", "M15,3.8 L15,8 L19,8 M7.5,12 L10,14.5 L15,10 M7.5,17.5 L16.5,17.5", 1.5)],
        "language": [("fill", "M3,3 L15,3 Q17,3 17,5 L17,12 Q17,14 15,14 L8,14 L4,17 L4,14 Q2,14 2,12 L2,5 Q2,3 3,3 Z", 0),
                     ("stroke", "M19,8 L20,8 Q22,8 22,10 L22,17 Q22,19 20,19 L19,19 L19,21 L15,18 L11,18 Q10,18 10,16", 2.1),
                     ("detail", "M6,10 L9,6 L12,10 M7,9 L11,9", 1.3)],
        "network": [("stroke", "M3,15 L7,15 L10,6 L14,19 L17,10 L21,10", 2.9),
                    ("fill", "M3,13 A2,2 0 1,0 3,17 A2,2 0 1,0 3,13 Z M21,8 A2,2 0 1,0 21,12 A2,2 0 1,0 21,8 Z", 0)],
        "ai": [("fill", "M12,2 L15.1,8.9 L22,12 L15.1,15.1 L12,22 L8.9,15.1 L2,12 L8.9,8.9 Z", 0),
               ("detail", "M12,7 L12,17 M7,12 L17,12", 1.5)],
        "browser": [("stroke", "M12,2.8 A9.2,9.2 0 1,0 12,21.2 A9.2,9.2 0 1,0 12,2.8 Z", 2.7),
                    ("fill", "M17,7 L14.5,14.5 L7,17 L9.5,9.5 Z", 0),
                    ("detail", "M10,14 L14,10", 1.2)],
        "camera": [("fill", "M4,7 L7,7 L9,4 L15,4 L17,7 L20,7 Q22,7 22,9 L22,19 Q22,21 20,21 L4,21 Q2,21 2,19 L2,9 Q2,7 4,7 Z", 0),
                   ("detail", "M12,9 A4.5,4.5 0 1,0 12,18 A4.5,4.5 0 1,0 12,9 Z M18.5,10 L19,10", 1.7)],
        "feed": [("fill", "M5,2.5 L19,2.5 Q20.5,2.5 20.5,4 L20.5,20 Q20.5,21.5 19,21.5 L5,21.5 Q3.5,21.5 3.5,20 L3.5,4 Q3.5,2.5 5,2.5 Z", 0),
                 ("detail", "M7,6.5 L11,6.5 L11,11 L7,11 Z M14,7 L17,7 M14,10.5 L17,10.5 M7,14.5 L17,14.5 M7,18 L17,18", 1.45)],
        "lock": [("stroke", "M6.5,10 L6.5,7.5 A5.5,5.5 0 0,1 17.5,7.5 L17.5,10", 3.0),
                 ("fill", "M6,10 L18,10 Q20.5,10 20.5,12.5 L20.5,19 Q20.5,21.5 18,21.5 L6,21.5 Q3.5,21.5 3.5,19 L3.5,12.5 Q3.5,10 6,10 Z", 0),
                 ("detail", "M12,14 L12,17.5", 2.5)],
        "swipe": [("stroke", "M3.5,8 L19.5,8 M15.5,4 L19.5,8 L15.5,12 M20.5,16 L4.5,16 M8.5,12 L4.5,16 L8.5,20", 2.8),
                  ("detail", "M5,8 L8,8 M16,16 L19,16", 1.0)],
    }
    glass_glyphs.update({
        "appearance": [
            [
                "fill",
                "M4,4 Q4,2.5 6,2.5 L18,2.5 Q21.5,2.5 21.5,6 L21.5,14 Q21.5,17 18,17 L9,17 L3,21 L4,16 Q2.5,15 2.5,13 L2.5,6 Q2.5,4 4,4 Z",
                0
            ],
            [
                "detail",
                "M7,7.5 L17,7.5 M7,12 L14,12",
                1.7
            ]
        ],
        "feature_browser": [
            [
                "stroke",
                "M12,3 A9,9 0 1,0 12,21 A9,9 0 1,0 12,3 Z M3,12 L21,12 M12,3 Q5,12 12,21 Q19,12 12,3",
                2.15
            ],
            [
                "detail",
                "M5,7.5 Q12,9.5 19,7.5",
                1
            ]
        ],
        "feature_shield": [
            [
                "fill",
                "M12,2.3 L20.6,5.7 L20,13 Q19,18.5 12,22 Q5,18.5 4,13 L3.4,5.7 Z",
                0
            ],
            [
                "detail",
                "M12,7 L12,16 M7.5,11.5 L16.5,11.5",
                2.1
            ]
        ],
        "feature_privacy": [
            [
                "stroke",
                "M2.7,12 Q12,1.7 21.3,12 Q12,22.3 2.7,12 Z",
                2.6
            ],
            [
                "fill",
                "M12,8.5 A3.5,3.5 0 1,0 12,15.5 A3.5,3.5 0 1,0 12,8.5 Z",
                0
            ],
            [
                "detail",
                "M4.2,20 L19.8,4",
                1.7
            ]
        ],
        "feature_productivity": [
            [
                "fill",
                "M4,4 L10,4 L13,7 L19.5,7 Q22,7 22,9.5 L22,19 Q22,21 19.5,21 L4.5,21 Q2,21 2,18.5 L2,6 Q2,4 4,4 Z",
                0
            ],
            [
                "detail",
                "M6.5,12 L17.5,12 M6.5,16.5 L14,16.5",
                1.7
            ]
        ],
        "feature_lock": [
            [
                "stroke",
                "M7,10 L7,7 A5,5 0 0,1 17,7 L17,10",
                2.8
            ],
            [
                "fill",
                "M6,10 L18,10 Q21,10 21,13 L21,18.5 Q21,21.5 18,21.5 L6,21.5 Q3,21.5 3,18.5 L3,13 Q3,10 6,10 Z",
                0
            ],
            [
                "detail",
                "M12,13.8 L12,17.6",
                2.4
            ]
        ],
        "feature_ai": [
            [
                "fill",
                "M12,2.5 L20.2,7.3 L20.2,16.7 L12,21.5 L3.8,16.7 L3.8,7.3 Z",
                0
            ],
            [
                "detail",
                "M8,9.5 L16,9.5 M8,14.5 L16,14.5 M12,6.8 L12,17.2",
                1.4
            ]
        ],
        "feature_feed": [
            [
                "fill",
                "M5.5,2.5 L18.5,2.5 Q20.5,2.5 20.5,4.5 L20.5,19.5 Q20.5,21.5 18.5,21.5 L5.5,21.5 Q3.5,21.5 3.5,19.5 L3.5,4.5 Q3.5,2.5 5.5,2.5 Z",
                0
            ],
            [
                "detail",
                "M7,7 L11,7 L11,11 L7,11 Z M14,7 L17,7 M14,11 L17,11 M7,15.5 L17,15.5 M7,18.5 L14,18.5",
                1.45
            ]
        ],
        "feature_language": [
            [
                "fill",
                "M4,3 L20,3 Q22,3 22,5 L22,19 Q22,21 20,21 L4,21 Q2,21 2,19 L2,5 Q2,3 4,3 Z",
                0
            ],
            [
                "detail",
                "M5,8 L13,8 M9,5.5 L9,13 M6,11 L13,15 M14.5,17.5 L17.5,11.5 L20,17.5 M15.5,15.5 L19,15.5",
                1.25
            ]
        ],
        "feature_network": [
            [
                "fill",
                "M5.5,2.8 L18.5,2.8 Q21,2.8 21,5.3 L21,18.7 Q21,21.2 18.5,21.2 L5.5,21.2 Q3,21.2 3,18.7 L3,5.3 Q3,2.8 5.5,2.8 Z",
                0
            ],
            [
                "detail",
                "M7,17.5 L7,13.5 M12,17.5 L12,9.5 M17,17.5 L17,6.5",
                2.15
            ]
        ]
    })
    if set(glass_glyphs) != set(vectors):
        raise SystemExit("Nabdh Glass icon inventory mismatch")
    glass_header = ('<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" '
        'xmlns:aapt="http://schemas.android.com/aapt" android:width="24dp" android:height="24dp" '
        'android:viewportWidth="24" android:viewportHeight="24">\n')
    # Medium teal endpoints retain legibility on both light and dark backgrounds.
    glass_colors = ("#FFB8E3E6", "#FF69BFC5", "#FF237F8B")
    glass_v24 = drawables.parent / "drawable-v24"
    glass_v24.mkdir(exist_ok=True)
    for name, parts in glass_glyphs.items():
        for gradient, folder in ((False, drawables), (True, glass_v24)):
            file = folder / ("nabdh_pulse_glass_" + name + ".xml")
            if file.exists():
                raise SystemExit("Nabdh Glass vector conflict: " + str(file))
            lines = [glass_header]
            for role, path, width in parts:
                attrs = '  <path android:pathData="' + path + '"'
                if role != "fill":
                    attrs += (' android:fillColor="@android:color/transparent"'
                              ' android:strokeWidth="' + str(width) + '"'
                              ' android:strokeLineCap="round" android:strokeLineJoin="round"')
                color_attr = "fillColor" if role == "fill" else "strokeColor"
                if role == "detail":
                    lines.append(attrs + ' android:strokeColor="#FFF2FCFC"/>\n')
                elif gradient:
                    lines.append(attrs + '>\n'
                        '    <aapt:attr name="android:' + color_attr + '">\n'
                        '      <gradient android:type="linear" android:startX="2" android:startY="2"'
                        ' android:endX="21" android:endY="22">\n'
                        '        <item android:offset="0.0" android:color="' + glass_colors[0] + '"/>\n'
                        '        <item android:offset="0.48" android:color="' + glass_colors[1] + '"/>\n'
                        '        <item android:offset="1.0" android:color="' + glass_colors[2] + '"/>\n'
                        '      </gradient>\n    </aapt:attr>\n  </path>\n')
                else:
                    lines.append(attrs + ' android:' + color_attr + '="#FF469DA8"/>\n')
            file.write_text("".join(lines) + '</vector>\n', encoding="utf-8")
    if len(ICON_INVENTORY) != 21 or set(vectors) != {key for _, key in ICON_INVENTORY}:
        raise SystemExit("incomplete icon inventory")
    registry = root / "TMessagesProj/src/main/java/org/telegram/ui/Components/NabdhIconRegistry.java"
    if registry.exists():
        raise SystemExit("icon registry collision")
    rows = []
    for original, key in ICON_INVENTORY:
        names = [original] + ["nabdh_" + pack + "_" + key for pack in PACKS]
        rows.append("        {" + ", ".join("R.drawable." + name for name in names) + "},")
    registry.write_text("""package org.telegram.ui.Components;

import org.telegram.messenger.R;

/** Generated from the single approved 21-icon inventory; resolve only original resources. */
public final class NabdhIconRegistry {
    private NabdhIconRegistry() {}
    private static final int[][] ICONS = {
""" + "\n".join(rows) + """
    };

    public static int resolve(String style, int original) {
        int column = NabdhAppearancePrefs.CLASSIC.equals(style) ? 0 :
                NabdhAppearancePrefs.DUOTONE.equals(style) ? 1 :
                NabdhAppearancePrefs.LINEAR.equals(style) ? 2 : 3;
        for (int[] row : ICONS) {
            if (row[0] == original) return row[column];
        }
        return original;
    }

    public static boolean isGlass(int resource) {
        for (int[] row : ICONS) {
            if (row[3] == resource) return true;
        }
        return false;
    }

    public static int[] originals() {
        int[] originals = new int[ICONS.length];
        for (int i = 0; i < ICONS.length; i++) originals[i] = ICONS[i][0];
        return originals;
    }
}
""", encoding="utf-8")

def require(condition, message):
    if not condition:
        raise AssertionError(message)

def verify_inventory(root, check_classic=True):
    root = Path(root)
    drawable = root / "res/drawable"
    registry = (root / "java/org/telegram/ui/Components/NabdhIconRegistry.java").read_text(encoding="utf-8")
    expected_rows = [[original] + ["nabdh_" + pack + "_" + key for pack in PACKS]
                     for original, key in ICON_INVENTORY]
    actual_rows = [re.findall(r"R\.drawable\.(\w+)", row)
                   for row in registry.splitlines() if row.strip().startswith("{R.drawable.")]
    require(actual_rows == expected_rows, "icon registry missing or miswired row")
    require(len(expected_rows) == 21 and all(len({row[col] for row in expected_rows}) == 21
                                            for col in range(4)), "all four columns must contain 21 unique resources")
    for col, pack in enumerate(PACKS, 1):
        actual = {p.stem for p in drawable.glob("nabdh_" + pack + "_*.xml")}
        require(actual == {row[col] for row in expected_rows}, "incomplete/extra " + pack + " pack")
    require(not list((root / "res").glob("drawable*/nabdh_bold_*.xml")), "removed Bold resources remain")
    for original, alt, linear, glass in expected_rows:
        if check_classic:
            require(any(p.is_file() for p in (root / "res").glob("drawable*/" + original + ".*")),
                    "missing Classic resource " + original)
        for name, alpha in ((alt, "0.22"), (linear, "0.00")):
            vector = ET.parse(drawable / (name + ".xml")).getroot()
            require(vector.tag == "vector" and len(vector) == 2 and
                    vector[0].get(NS + "fillAlpha") == alpha and
                    all(p.get(NS + "pathData") for p in vector), "invalid " + name)
        fallback = ET.parse(drawable / (glass + ".xml")).getroot()
        gradient = ET.parse(root / "res/drawable-v24" / (glass + ".xml")).getroot()
        require(2 <= len(gradient) <= 3 and
                [p.get(NS + "pathData") for p in gradient] == [p.get(NS + "pathData") for p in fallback],
                "Glass fallback geometry mismatch " + glass)
        gradients = [g for p in gradient for g in p.findall(AAPT + "attr/gradient")]
        require(gradients and all([i.get(NS + "color") for i in g] ==
                ["#FFB8E3E6", "#FF69BFC5", "#FF237F8B"] for g in gradients),
                "missing signature glass gradient " + glass)
        require(all(p.get(NS + "pathData") and not p.get(NS + "pathData").startswith("M1.8,7 Q1.8,1.8")
                    for p in gradient), "external Glass frame or empty glyph " + glass)
    require({p.stem for p in (root / "res/drawable-v24").glob("nabdh_pulse_glass_*.xml")} ==
            {row[3] for row in expected_rows}, "incomplete API24 Glass pack")

def self_test():
    import subprocess
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        main = root / "TMessagesProj/src/main"
        (main / "res/drawable").mkdir(parents=True)
        components = main / "java/org/telegram/ui/Components"
        components.mkdir(parents=True)
        install_icons(root)
        verify_inventory(main, check_classic=False)
        victim = main / "res/drawable/nabdh_linear_appearance.xml"
        saved = victim.read_bytes()
        victim.unlink()
        try:
            verify_inventory(main, check_classic=False)
        except AssertionError:
            pass
        else:
            raise AssertionError("missing icon incorrectly accepted")
        victim.write_bytes(saved)
        java = root / "java"
        def write(name, content):
            dest = java / name
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_text(content, encoding="utf-8")
        ids = sorted({row for orig, key in ICON_INVENTORY for row in
                      [orig] + ["nabdh_" + p + "_" + key for p in PACKS]} |
                     {"notification", "nabdh_notification_symbol"})
        write("org/telegram/messenger/R.java", "package org.telegram.messenger; public class R { public static class drawable {" +
              "".join("public static final int " + name + "=" + str(i+1) + ";" for i,name in enumerate(ids)) + "}}")
        write("android/content/Context.java", "package android.content; public class Context { public static final int MODE_PRIVATE=0; public final SharedPreferences prefs=new SharedPreferences(); public SharedPreferences getSharedPreferences(String s,int m){return prefs;} }")
        write("android/content/SharedPreferences.java", """package android.content; import java.util.*; public class SharedPreferences {
 public final Map<String,Object> m=new HashMap<>(); public String getString(String k,String d){return (String)m.getOrDefault(k,d);} public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);} public int getInt(String k,int d){return (Integer)m.getOrDefault(k,d);} public Editor edit(){return new Editor();} public class Editor { public Editor putString(String k,String v){m.put(k,v);return this;} public Editor putBoolean(String k,boolean v){m.put(k,v);return this;} public Editor putInt(String k,int v){m.put(k,v);return this;} public void apply(){} }}""")
        write("android/widget/ImageView.java", "package android.widget; public class ImageView {public boolean cleared; public void clearColorFilter(){cleared=true;} public void setColorFilter(int n){cleared=false;}}")
        write("org/telegram/messenger/ApplicationLoader.java", "package org.telegram.messenger; public class ApplicationLoader {public static android.content.Context applicationContext;}")
        write("org/telegram/ui/Components/IconTest.java", """package org.telegram.ui.Components;
import android.content.Context; import android.widget.ImageView; import java.util.*;
public class IconTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  Context c=new Context(); String[] styles={"classic","duotone","linear","pulse_glass"};
  check(NabdhAppearancePrefs.iconStyle(c).equals("pulse_glass"));
  c.prefs.m.put("icon_style","bold"); check(NabdhAppearancePrefs.iconStyle(c).equals("pulse_glass"));
  check(c.prefs.m.get("icon_style").equals("pulse_glass"));
  c.prefs.m.clear(); c.prefs.m.put("nabdh_duotone",true); check(NabdhAppearancePrefs.iconStyle(c).equals("duotone"));
  int[] originals=NabdhIconRegistry.originals(); check(originals.length==21);
  for(String style:styles){
    NabdhAppearancePrefs.setIconStyle(c,style); check(NabdhAppearancePrefs.iconStyle(c).equals(style));
    Set<Integer> seen=new HashSet<>(); for(int original:originals){
      int icon=NabdhAppearancePrefs.icon(c,original); check(seen.add(icon));
      if(style.equals("classic")) check(icon==original);
      ImageView v=new ImageView(); NabdhAppearancePrefs.applyIconTint(v,icon,123);
      check(v.cleared==style.equals("pulse_glass"));
    }
    check(seen.size()==21); check(NabdhAppearancePrefs.icon(c,-42)==-42);
  }
  boolean rejected=false; try{NabdhAppearancePrefs.setIconStyle(c,"bold");}catch(IllegalArgumentException e){rejected=true;} check(rejected);
  System.out.println("PASS: 21 x 4 runtime mappings, default, migration, intrinsic tint and unknown passthrough");
 }}""")
        prefs = Path(__file__).resolve().parents[1] / "overlay/java/NabdhAppearancePrefs.java"
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", str(root / "classes"),
                        *map(str, java.rglob("*.java")), str(prefs), str(components / "NabdhIconRegistry.java")], check=True)
        subprocess.run(["java", "-cp", str(root / "classes"), "org.telegram.ui.Components.IconTest"], check=True)
    print("PASS: complete 21-icon inventory, real gradients, missing resource negative test")

if __name__ == "__main__":
    self_test()
