#!/usr/bin/env python3
"""Expose transfer controls and apply bounded windows to the pinned scheduler."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

project = Path(sys.argv[1]) / "TMessagesProj"
java = project / "src/main/java/org/telegram"
native = project / "jni/tgnet"


def edit(path, anchor, replacement):
    source = path.read_text(encoding="utf-8")
    if source.count(anchor) != 1:
        raise SystemExit(f"{path.name}: transfer boost anchor changed: {anchor}")
    path.write_text(source.replace(anchor, replacement, 1), encoding="utf-8")


template = Path(__file__).resolve().parents[1] / "overlay/java/NabdhTransferSpeed.java"
(java / "messenger" / template.name).write_bytes(template.read_bytes())

settings = java / "ui/NabdhGramFeatureCategoryActivity.java"
edit(settings, """        // Real native Telegram data/auto-download and storage screens. No
        // fake "AI optimizer" toggle or modification to transfer limits.""", """        if (featureId == 501) addNabdhTransferSpeed(context, content);""")
anchor = "    private void addNabdhNetworkTools(Context context, LinearLayout content) {"
edit(settings, anchor, """    private void addNabdhTransferSpeed(Context context, LinearLayout content) {
        var preferences = org.telegram.messenger.MessagesController.getMainSettings(currentAccount);
        var card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(org.telegram.messenger.LocaleController.isRTL
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        card.setBackground(org.telegram.ui.Components.NabdhGlassRowDecoration.newCardBackground());
        org.telegram.ui.Components.NabdhGlassRowDecoration.padCardContent(card, 0, 6);
        var cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = nabdhDp(context, 12);
        content.addView(card, cardParams);

        var title = new TextView(context);
        title.setText(nabdhText(context, R.string.NabdhDownloadBoost));
        title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        title.setTypeface(org.telegram.messenger.AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        title.setTextSize(16);
        title.setGravity(android.view.Gravity.START);
        title.setPaddingRelative(nabdhDp(context, 22), nabdhDp(context, 12), nabdhDp(context, 22), 0);
        card.addView(title, new LinearLayout.LayoutParams(-1, -2));

        var download = new org.telegram.ui.Components.SlideChooseView(context, getResourceProvider());
        download.setId(View.generateViewId());
        title.setLabelFor(download.getId());
        download.setOptions(org.telegram.messenger.NabdhTransferSpeed.downloadMode(currentAccount),
                nabdhText(context, R.string.NabdhTransferOff),
                nabdhText(context, R.string.NabdhTransferFast),
                nabdhText(context, R.string.NabdhTransferUltra));
        download.setCallback(mode -> preferences.edit()
                .putInt(org.telegram.messenger.NabdhTransferSpeed.DOWNLOAD_MODE, mode).apply());
        card.addView(download, new LinearLayout.LayoutParams(-1, -2));

        var upload = new org.telegram.ui.Cells.TextCheckCell(context, getResourceProvider());
        upload.setTextAndCheck(nabdhText(context, R.string.NabdhUploadBoost),
                org.telegram.messenger.NabdhTransferSpeed.uploadEnabled(currentAccount), false);
        upload.setOnClickListener(view -> {
            boolean enabled = !org.telegram.messenger.NabdhTransferSpeed.uploadEnabled(currentAccount);
            preferences.edit().putBoolean(org.telegram.messenger.NabdhTransferSpeed.UPLOAD_BOOST, enabled).apply();
            upload.setChecked(enabled);
        });
        card.addView(upload, new LinearLayout.LayoutParams(-1, -2));

        TextView note = new TextView(context);
        note.setText(nabdhText(context, R.string.NabdhTransferBoostInfo));
        note.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setTextSize(13);
        note.setGravity(android.view.Gravity.START);
        note.setPaddingRelative(nabdhDp(context, 16), nabdhDp(context, 6),
                nabdhDp(context, 16), nabdhDp(context, 8));
        content.addView(note);
    }

""" + anchor)

download = java / "messenger/FileLoadOperation.java"
anchor = "        int requestLimit = currentMaxDownloadRequests;"
edit(download, anchor, """        boolean slow = ApplicationLoader.isConnectionSlow();
        int boost = !slow && useDownloadByteBudget && totalBytesCount >= NabdhTransferSpeed.MIN_DOWNLOAD_BYTES
                && !isStory && !isStream && !isPreloadVideoOperation && stream == null
                && (streamListeners == null || streamListeners.isEmpty())
                ? NabdhTransferSpeed.downloadMode(currentAccount) : NabdhTransferSpeed.OFF;
        int requestLimit = currentMaxDownloadRequests;
        if (boost == NabdhTransferSpeed.FAST) {
            requestLimit += requestLimit / 2;
        } else if (boost == NabdhTransferSpeed.ULTRA) {
            requestLimit = 2 * requestLimit + requestLimit / 2;
        }""")
edit(download, "                && ApplicationLoader.isConnectionSlow()) {", "                && slow) {")
edit(download, "                flags |= ConnectionsManager.RequestFlagDownloadByteBudget;", """                flags |= ConnectionsManager.RequestFlagDownloadByteBudget;
                if (boost == NabdhTransferSpeed.FAST) {
                    flags |= ConnectionsManager.RequestFlagNabdhDownloadFast;
                } else if (boost == NabdhTransferSpeed.ULTRA) {
                    flags |= ConnectionsManager.RequestFlagNabdhDownloadUltra;
                }""")

upload = java / "messenger/FileUploadOperation.java"
edit(upload, "        if (!slowNetwork) return maxRequestsCount;", """        if (!slowNetwork) {
            if (isBigFile && !isEncrypted && estimatedSize == 0
                    && !uploadFirstPartLater && !nextPartFirst && NabdhTransferSpeed.uploadEnabled(currentAccount)) {
                return Math.max(maxRequestsCount, NabdhTransferSpeed.UPLOAD_BUDGET_KIB * 1024 / uploadChunkSize);
            }
            return maxRequestsCount;
        }""")

anchor = "    public final static int RequestFlagDownloadByteBudget = 262144;"
edit(java / "tgnet/ConnectionsManager.java", anchor, anchor + """
    public final static int RequestFlagNabdhDownloadFast = 524288;
    public final static int RequestFlagNabdhDownloadUltra = 1048576;""")
edit(native / "Defines.h", "    RequestFlagDownloadByteBudget = 262144", """    RequestFlagDownloadByteBudget = 262144,
    RequestFlagNabdhDownloadFast = 524288,
    RequestFlagNabdhDownloadUltra = 1048576""")
edit(native / "DownloadRequestBudget.h",
    "    bool acquire(uint32_t dc, bool small, uint32_t bytes) {",
    """    bool acquire(uint32_t dc, bool small, uint32_t bytes, bool fast = false, bool ultra = false) {
        // All modes share the same accounting bucket for this DC and lane.
        const uint32_t window = small ? limit : ultra ? 2 * limit + limit / 2 : fast ? limit + limit / 2 : limit;""")
edit(native / "DownloadRequestBudget.h", "if (bytes > limit || current > limit - bytes)",
     "if (bytes > window || current > window - bytes)")
# 13.5 moved scheduling to the engine and stopped retaining the slow flag.
# Keep it on the same queue as networkAvailable so queued boosts also stop.
edit(native / "ConnectionsManager.h", "    bool networkAvailable = true;",
     "    bool networkAvailable = true;\n    bool networkSlow = false;")
edit(native / "ConnectionsManager.cpp", "        engineNetworkChanged(value, type);",
     "        networkSlow = slow;\n        engineNetworkChanged(value, type);")
anchor = "                    if (!downloadBudget.acquire(datacenterId, (request->requestFlags & RequestFlagSmallDownload) != 0, bytes)) {"
edit(native / "ConnectionsManagerEngine.cpp", anchor, """                    const bool fast = !networkSlow && (request->requestFlags & RequestFlagNabdhDownloadFast) != 0;
                    const bool ultra = !networkSlow && (request->requestFlags & RequestFlagNabdhDownloadUltra) != 0;
                    if (!downloadBudget.acquire(datacenterId, (request->requestFlags & RequestFlagSmallDownload) != 0,
                                                bytes, fast, ultra)) {""")

strings = {
    "NabdhDownloadBoost": ("Download speed boost", "تسريع التنزيل"),
    "NabdhUploadBoost": ("Upload speed boost", "تسريع الرفع"),
    "NabdhTransferOff": ("Off", "متوقف"),
    "NabdhTransferFast": ("Fast", "سريع"),
    "NabdhTransferUltra": ("Ultra", "فائق"),
    "NabdhTransferBoostInfo": (
        "Boost parallel transfers for large files on a fast connection. On slow connections and during streaming downloads, the app uses standard scheduling.",
        "يزيد عدد الأجزاء التي تُنقل بالتوازي للملفات الكبيرة على الاتصال السريع. يعود التطبيق إلى الجدولة العادية عند بطء الاتصال أو عند بث الفيديو."),
}
for index, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>' for key, value in strings.items())
    (project / "src/main/res" / locale / "nabdh_transfer_speed.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + rows + "\n</resources>\n",
        encoding="utf-8")
print("PASS: download and upload boost settings and bounded native scheduling")
