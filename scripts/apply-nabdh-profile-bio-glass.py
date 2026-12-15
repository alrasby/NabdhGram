#!/usr/bin/env python3
"""Clip the profile biography ripple to its Glass card; preserve the native text mask."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-profile-bio-glass.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]).resolve() / "TMessagesProj/src/main/java/org/telegram/ui"

def replace_exact(source, old, new, name):
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{name}: expected 1 pinned native anchor, found {count}")
    return source.replace(old, new, 1)

cell = root / "Cells/AboutLinkCell.java"
source = cell.read_text(encoding="utf-8")
source = replace_exact(
    source,
    "    private void setShowMoreMarginBottom(int marginBottom) {",
    """    public void nabdhApplyProfileGlassRipple() {
        android.graphics.drawable.GradientDrawable mask =
                new android.graphics.drawable.GradientDrawable();
        mask.setColor(android.graphics.Color.WHITE);
        mask.setCornerRadius(org.telegram.messenger.AndroidUtilities.dp(20));
        rippleBackground = new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                        Theme.getColor(Theme.key_listSelector, resourcesProvider)),
                null, new android.graphics.drawable.InsetDrawable(mask,
                        org.telegram.messenger.AndroidUtilities.dp(10),
                        org.telegram.messenger.AndroidUtilities.dp(2),
                        org.telegram.messenger.AndroidUtilities.dp(10),
                        org.telegram.messenger.AndroidUtilities.dp(2)));
        if (container.getBackground() != null) {
            container.setBackground(rippleBackground);
        }
    }

    private void setShowMoreMarginBottom(int marginBottom) {""",
    "AboutLinkCell explicit Glass ripple")
cell.write_text(source, encoding="utf-8")

profile = root / "ProfileActivity.java"
source = profile.read_text(encoding="utf-8")
anchor = """                    };
                    break;
                }
                case VIEW_TYPE_TEXT: {"""
updated = """                    };
                    aboutLinkCell.nabdhApplyProfileGlassRipple();
                    break;
                }
                case VIEW_TYPE_TEXT: {"""
source = replace_exact(source, anchor, updated,
                       "ProfileActivity ABOUT_LINK construction")
profile.write_text(source, encoding="utf-8")
print("PASS: profile biography ripple is clipped to the Glass card")
