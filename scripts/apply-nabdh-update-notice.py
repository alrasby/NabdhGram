#!/usr/bin/env python3
"""Install direct-APK update notices without changing Telegram protocols."""
from pathlib import Path
from xml.sax.saxutils import escape
import sys

def once(s, old, new):
    if s.count(old) != 1:
        raise SystemExit("Update notice anchor drift: " + old)
    return s.replace(old, new, 1)

def apply(root):
    repo = Path(__file__).resolve().parents[1]
    main = root / "TMessagesProj/src/main"
    ui = main / "java/org/telegram/ui"
    for name in ("NabdhUpdateNotice.java", "NabdhUpdatePolicy.java"):
        target = ui / name
        if target.exists():
            raise SystemExit("Update notice collision: " + str(target))
        target.write_bytes((repo / "overlay/java" / name).read_bytes())
    dialogs = ui / "DialogsActivity.java"
    src = dialogs.read_text(encoding="utf-8")
    anchor = "        // Only the native main chat list owns these presentation controls.\n        if (initialDialogsType == DIALOGS_TYPE_DEFAULT && !onlySelect && folderId == 0 && communityId == 0) {"
    src = once(src, anchor, anchor + "\n            NabdhUpdateNotice.resume(this);")
    anchor = "    public void onPause() {"
    src = once(src, anchor, anchor + "\n        NabdhUpdateNotice.pause(this);")
    dialogs.write_text(src, encoding="utf-8")
    hub = ui / "NabdhGramSettingsActivity.java"
    src = hub.read_text(encoding="utf-8")
    anchor = "        fragmentView = scroll;"
    src = once(src, anchor, """        if (NabdhUpdateNotice.directDistribution(context)) {
            org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                    NabdhStrings.get(context, R.string.NabdhUpdateCheck),
                    NabdhStrings.get(context, R.string.NabdhUpdateCheckInfo),
                    R.drawable.settings_features, () -> NabdhUpdateNotice.check(this, true));
            org.telegram.ui.Components.NabdhCompactSettings.row(context, content,
                    NabdhStrings.get(context, R.string.NabdhUpdateAuto), null,
                    R.drawable.settings_features, () -> NabdhUpdateNotice.settings(this));
        }
""" + anchor)
    hub.write_text(src, encoding="utf-8")
    strings = {
      "values": {
        "Check": "Check for updates", "CheckInfo": "Check the official release announcement; downloads remain in the Telegram channel.",
        "Auto": "Automatic update alerts", "AutoEnabled": "Enabled. The app checks the official public Telegram channel while the chat list is open. This check sends no chat or account data.",
        "AutoDisabled": "Disabled. You can still check manually.",
        "Enable": "Enable", "Disable": "Disable", "Close": "Close",
        "Title": "NabdhGram update", "Available": "NabdhGram %1$s is available. Open the official channel to download it.",
        "Channel": "Download update", "WhatsNew": "New in this version", "NotesUnavailable": "The release notes have not been published. See the official channel.", "Error": "Could not check for updates. Try again.",
        "NoAnnouncement": "No public update announcement is currently published.", "Current": "No newer announced version is available."
      },
      "values-ar": {
        "Check": "التحقق من التحديثات", "CheckInfo": "تحقق من إعلان الإصدار الرسمي؛ التحميل من قناة تيليجرام.",
        "Auto": "تنبيهات التحديث التلقائية", "AutoEnabled": "مفعّلة. يتحقق التطبيق من قناة تيليجرام الرسمية العامة أثناء فتح قائمة المحادثات، دون إرسال بيانات المحادثات أو الحساب.",
        "AutoDisabled": "متوقفة. يمكنك التحقق يدويًا.",
        "Enable": "تفعيل", "Disable": "إيقاف", "Close": "إغلاق",
        "Title": "تحديث نبض جرام", "Available": "يتوفر نبض جرام %1$s. افتح القناة الرسمية للتحميل.",
        "Channel": "تحميل التحديث", "WhatsNew": "ما الجديد في هذا الإصدار؟", "NotesUnavailable": "لم تُنشر تفاصيل التحديث بعد. راجع القناة الرسمية.", "Error": "تعذر التحقق من التحديثات. حاول مجددًا.",
        "NoAnnouncement": "لا يوجد إعلان تحديث منشور حاليًا.", "Current": "لا يوجد إصدار أحدث معلن عنه."
      }
    }
    for locale, entries in strings.items():
        path = main / "res" / locale / "nabdh_update_notice.xml"
        if path.exists():
            raise SystemExit("Update notice resources already exist")
        rows = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
        rows += [f'    <string name="NabdhUpdate{k}">{escape(v)}</string>' for k,v in entries.items()]
        path.write_text("\n".join(rows + ["</resources>", ""]), encoding="utf-8")
    print("PASS: direct-APK update notice overlay installed")

if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: apply-nabdh-update-notice.py TELEGRAM_SOURCE")
    apply(Path(sys.argv[1]).resolve())
