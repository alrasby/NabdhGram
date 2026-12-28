#!/usr/bin/env python3
"""Round native Telegram settings and profile touch selectors (UI only)."""
from pathlib import Path
import sys
if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-glass-native-settings-profile.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]) / "TMessagesProj/src/main/java/org/telegram/ui"
changes = [
    ("SettingsActivity.java",
     "        listView.setSections();\n",
     "        listView.setSections();\n        if (!org.telegram.ui.Components.NabdhAppearancePrefs.isClassic()) listView.setSelectorRadius(17);\n"),
    ("ProfileActivity.java",
     "        listView.setSections();\n        listView.applyPaddingToSections = false;",
     "        listView.setSections();\n        if (!org.telegram.ui.Components.NabdhAppearancePrefs.isClassic()) listView.setSelectorRadius(17);\n        listView.applyPaddingToSections = false;"),
]
for name, anchor, replacement in changes:
    p = root / name
    source = p.read_text(encoding="utf-8")
    if source.count(anchor) != 1:
        raise SystemExit(f"Unexpected native UI anchor: {name}")
    p.write_text(source.replace(anchor, replacement, 1), encoding="utf-8")
    print(f"Applied rounded native selector: {name}")

# Theme preview clears cached tabs before the next settings view is created.
def patch_lifecycle(name, changes):
    path = root / name
    code = path.read_text(encoding="utf-8")
    for old, new in changes:
        if code.count(old) != 1:
            raise SystemExit(f"{name}: expected one lifecycle anchor: {old[:90]}")
        code = code.replace(old, new, 1)
    path.write_text(code, encoding="utf-8")


patch_lifecycle("SettingsActivity.java", [
    ("        versionView = new TextView(context);",
     """        versionView = new TextView(context);
        versionView.setTypeface(AndroidUtilities.getTypeface("fonts/rregular.ttf"));"""),
    ("            titleView.setText(title);\n            subtitleView.setVisibility((twoLines",
     """            android.graphics.Typeface face = AndroidUtilities.getTypeface("fonts/rregular.ttf");
            titleView.setTypeface(face);
            subtitleView.setTypeface(face);
            valueView.setTypeface(face);
            titleView.setText(title);
            subtitleView.setVisibility((twoLines"""),
    ("        if (ignoreClearViews) return;\n        super.clearViews();",
     """        if (ignoreClearViews) return;
        if (actionBarVisibleAnimator != null) {
            actionBarVisibleAnimator.cancel();
            actionBarVisibleAnimator = null;
        }
        super.clearViews();"""),
    ("""            public void notifyDataSetChanged() {
                listView.adapter.update(true);
            }""",
     """            public void notifyDataSetChanged() {
                if (search == this && fragmentView != null && listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            }"""),
    ("""            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateActionBarVisible();""",
     """            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (recyclerView != listView || fragmentView == null) return;
                updateActionBarVisible();"""),
    ("    private void updateActionBarVisible(boolean force, boolean animated) {",
     """    private void updateActionBarVisible(boolean force, boolean animated) {
        if (simpleActionBar == null || listView == null || searchItem == null) return;"""),
    ("        if (listView.adapter != null) {\n            listView.adapter.update(false);",
     "        if (listView != null && listView.adapter != null) {\n            listView.adapter.update(false);"),
    ("    private void setActionBarVisibilityFactor(float factor) {",
     """    private void setActionBarVisibilityFactor(float factor) {
        if (simpleActionBar == null) return;"""),
])
patch_lifecycle("ViewPagerActivity.java", [
    ("    protected void clearAllHiddenFragments() {",
     """    protected void clearAllHiddenFragments() {
        if (viewPager == null || fragmentView == null) return;"""),
    ("            if (position == visiblePosition) {",
     "            if (position == visiblePosition || viewPager.getPositionVisibility(position) > 0f) {"),
])
patch_lifecycle("MainTabsActivity.java", [
    ("""            tabs[index].setOnClickListener(v -> {
                if (viewPager.isManualScrolling() || viewPager.isTouch()) {""",
     """            tabs[index].setOnClickListener(v -> {
                if (fragmentView == null || v != tabs[index] || viewPager == null
                        || viewPager.isManualScrolling() || viewPager.isTouch()) {"""),
    ("""            public void renderNodeCalculateHash(IBlur3Hash hash) {
                hash.add(getThemedColor(Theme.key_windowBackgroundWhite));""",
     """            public void renderNodeCalculateHash(IBlur3Hash hash) {
                hash.add(getThemedColor(Theme.key_windowBackgroundWhite));
                if (fragmentView == null || fragmentView != contentView) return;"""),
    ("""            public void renderNodeUpdateDisplayList(Canvas canvas) {
                final int width = fragmentView.getMeasuredWidth();
                final int height = fragmentView.getMeasuredHeight();

                canvas.drawColor(getThemedColor(Theme.key_windowBackgroundWhite));""",
     """            public void renderNodeUpdateDisplayList(Canvas canvas) {
                canvas.drawColor(getThemedColor(Theme.key_windowBackgroundWhite));
                if (fragmentView == null || fragmentView != contentView) return;

                final int width = fragmentView.getMeasuredWidth();
                final int height = fragmentView.getMeasuredHeight();"""),
])

# Profile action buttons are painted by a custom View, not a RecyclerView selector.
# Draw one static, rounded press tint under the currently touched action.
actions = root / "Components/ProfileActionsView.java"
source = actions.read_text(encoding="utf-8")
old = "    private final Paint paint = new Paint();"
if source.count(old) != 1:
    raise SystemExit("ProfileActionsView paint anchor changed")
source = source.replace(old, old + """
    private final Paint nabdhPressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);""", 1)
old = "        canvas.clipRect(action.rect);\n\n        updateBounds(action);"
if source.count(old) != 1:
    raise SystemExit("ProfileActionsView action drawing anchor changed")
source = source.replace(old, """        canvas.clipRect(action.rect);
        // Consistent Glass tiles behind all profile action icons, with a
        // stronger native press state. These never intercept touch handling.
        final int nabdhStyle = org.telegram.ui.Components.NabdhAppearancePrefs.uiStyle();
        if (nabdhStyle != NabdhAppearancePrefs.UI_CLASSIC) {
            int nabdhAccent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
            final float nabdhRadius = nabdhStyle == 1
                    ? Math.min(getRoundRadius(), AndroidUtilities.dp(16))
                    : nabdhStyle == 2 ? Math.min(getRoundRadius(), AndroidUtilities.dp(24))
                    : getRoundRadius();
            nabdhPressPaint.setStyle(Paint.Style.FILL);
            nabdhPressPaint.setColor(android.graphics.Color.argb(hit == action ? 52 : nabdhStyle == 1 ? 30 : 19,
                    android.graphics.Color.red(nabdhAccent),
                    android.graphics.Color.green(nabdhAccent),
                    android.graphics.Color.blue(nabdhAccent)));
            canvas.drawRoundRect(action.rect, nabdhRadius, nabdhRadius, nabdhPressPaint);
            nabdhPressPaint.setStyle(Paint.Style.STROKE);
            nabdhPressPaint.setStrokeWidth(AndroidUtilities.dpf2(.75f));
            nabdhPressPaint.setColor(android.graphics.Color.argb(nabdhStyle < 2 ? 0 : hit == action ? 95 : 53,
                    android.graphics.Color.red(nabdhAccent),
                    android.graphics.Color.green(nabdhAccent),
                    android.graphics.Color.blue(nabdhAccent)));
            canvas.drawRoundRect(action.rect, nabdhRadius, nabdhRadius, nabdhPressPaint);
            nabdhPressPaint.setStyle(Paint.Style.FILL);
        }

        updateBounds(action);""", 1)
old = "                    hit.bounce.setPressed(true);"
if source.count(old) != 1:
    raise SystemExit("ProfileActionsView touch start anchor changed")
source = source.replace(old, old + "\n                    invalidate();", 1)
# Ensure pressed background clears on action completion and drag cancellation.
old = "hit.bounce.setPressed(false);"
if source.count(old) != 2:
    raise SystemExit("ProfileActionsView touch reset anchors changed")
source = source.replace(old, old + "\n                    invalidate();")
actions.write_text(source, encoding="utf-8")
