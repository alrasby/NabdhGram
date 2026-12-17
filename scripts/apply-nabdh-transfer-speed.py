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
        // fake "AI optimizer" toggle or modification to transfer limits.""", """        addNabdhTransferSpeed(context, content);""")
anchor = "    private void addNabdhNetworkTools(Context context, LinearLayout content) {"
edit(settings, anchor, """    private void addNabdhTransferSpeed(Context context, LinearLayout content) {
        var preferences = org.telegram.messenger.MessagesController.getMainSettings(currentAccount);
        int[] modes = {R.string.NabdhTransferOff, R.string.NabdhTransferFast, R.string.NabdhTransferUltra};
        var download = new org.telegram.ui.Cells.TextSettingsCell(context);
        Runnable refresh = () -> download.setTextAndValue(nabdhText(context, R.string.NabdhDownloadBoost),
                nabdhText(context, modes[org.telegram.messenger.NabdhTransferSpeed.downloadMode(currentAccount)]), true);
        refresh.run();
        content.addView(download);
        download.setOnClickListener(view -> {
            int selected = org.telegram.messenger.NabdhTransferSpeed.downloadMode(currentAccount);
            CharSequence[] choices = new CharSequence[modes.length];
            for (int i = 0; i < modes.length; i++) {
                choices[i] = (i == selected ? "✓  " : "") + nabdhText(context, modes[i]);
            }
            showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(context, getResourceProvider())
                    .setTitle(nabdhText(context, R.string.NabdhDownloadBoost))
                    .setItems(choices, (dialog, which) -> {
                        preferences.edit().putInt(org.telegram.messenger.NabdhTransferSpeed.DOWNLOAD_MODE, which).apply();
                        refresh.run();
                    }).create());
        });
        var upload = new org.telegram.ui.Cells.TextCheckCell(context);
        upload.setTextAndCheck(nabdhText(context, R.string.NabdhUploadBoost),
                org.telegram.messenger.NabdhTransferSpeed.uploadEnabled(currentAccount), true);
        upload.setOnClickListener(view -> {
            boolean enabled = !org.telegram.messenger.NabdhTransferSpeed.uploadEnabled(currentAccount);
            preferences.edit().putBoolean(org.telegram.messenger.NabdhTransferSpeed.UPLOAD_BOOST, enabled).apply();
            upload.setChecked(enabled);
        });
        content.addView(upload);
        TextView note = new TextView(context);
        note.setText(nabdhText(context, R.string.NabdhTransferBoostInfo));
        note.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setTextSize(13);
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
            requestLimit *= 2;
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
        const uint32_t window = small ? limit : ultra ? 2 * limit : fast ? limit + limit / 2 : limit;""")
edit(native / "DownloadRequestBudget.h", "if (bytes > limit || current > limit - bytes)",
     "if (bytes > window || current > window - bytes)")
anchor = "                    if (!downloadBudget.acquire(datacenterId, (request->requestFlags & RequestFlagSmallDownload) != 0, bytes)) {"
edit(native / "ConnectionsManager.cpp", anchor, """                    const bool fast = !networkSlow && (request->requestFlags & RequestFlagNabdhDownloadFast) != 0;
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
