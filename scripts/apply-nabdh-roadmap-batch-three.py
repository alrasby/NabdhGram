#!/usr/bin/env python3
"""Expose the v1.5 reminders, Workspace and unread digest on native screens."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"
templates = Path(__file__).resolve().parents[1] / "overlay/java"


def edit(path, *replacements):
    source = path.read_text(encoding="utf-8")
    for old, new in replacements:
        if source.count(old) != 1:
            raise SystemExit(f"{path.name}: roadmap batch three anchor changed: {old[:88]}")
        source = source.replace(old, new, 1)
    path.write_text(source, encoding="utf-8")


for name, folder in (("NabdhReminderCenter.java", "Components"), ("NabdhReminderCadence.java", "")):
    (ui / folder / name).write_bytes((templates / name).read_bytes())

anchor = "                } else if (id == NABDH_TRANSLATE_DRAFT) {"
menu = "            translateItem = headerItem.lazilyAddSubItem(translate, R.drawable.msg_translate, LocaleController.getString(R.string.TranslateMessage));"
edit(ui / "ChatActivity.java",
     (anchor, """                } else if (id == 11011) {
                    org.telegram.ui.Components.NabdhReminderCenter.chooseTime(ChatActivity.this, getDialogId(), 0);
""" + anchor),
     (menu, """            if (chatMode == MODE_DEFAULT && !isSecretChat() && !isPeerNoForwards()
                    && !org.telegram.ui.Components.NabdhChatLock.isLocked(context, currentAccount, getDialogId())) {
                headerItem.lazilyAddSubItem(11011, R.drawable.msg_calendar2,
                        NabdhStrings.get(context, R.string.NabdhReminderChat));
            }
""" + menu))

anchor = "            addNabdhFeatureMenu(context, content);"
edit(ui / "NabdhGramFeatureCategoryActivity.java",
     (anchor, anchor + """
            if (titleRes == R.string.NabdhProductivityTitle) {
                nabdhV1Button(context, content, R.string.NabdhReminderCenter,
                        () -> org.telegram.ui.Components.NabdhReminderCenter.show(this));
            }"""))

strings = {
    "NabdhReminderCenter": ("Smart reminders", "التذكيرات الذكية"),
    "NabdhReminderChat": ("Remind me about this chat", "ذكّرني بهذه المحادثة"),
    "NabdhReminderEmpty": ("No active reminders in this account.", "لا توجد تذكيرات نشطة في هذا الحساب."),
    "NabdhReminderOpen": ("Open source chat", "فتح المحادثة الأصلية"),
    "NabdhReminderSnooze": ("Snooze 15 minutes", "تأجيل ١٥ دقيقة"),
    "NabdhReminderPostpone": ("Postpone by 15 minutes", "تأخير الموعد ١٥ دقيقة"),
    "NabdhReminderCancel": ("Cancel reminder", "إلغاء التذكير"),
    "NabdhReminderThirty": ("In 30 minutes", "بعد ٣٠ دقيقة"),
    "NabdhReminderTwoHours": ("In two hours", "بعد ساعتين"),
    "NabdhReminderDate": ("Choose date and time", "اختيار التاريخ والوقت"),
    "NabdhReminderFuture": ("Choose a time in the future.", "اختر وقتًا في المستقبل."),
    "NabdhReminderRepeat": ("Repeat reminder", "تكرار التذكير"),
    "NabdhReminderOnce": ("Once", "مرة واحدة"),
    "NabdhReminderDaily": ("Daily", "يوميًا"),
    "NabdhReminderWeekly": ("Weekly", "أسبوعيًا"),
    "NabdhReminderSaved": ("Local reminder scheduled.", "تمت جدولة التذكير على الجهاز."),
    "NabdhWorkspaceChecklistHint": ("One checklist item per line", "عنصر واحد في كل سطر من قائمة التحقق"),
    "NabdhWorkspaceEditPlan": ("Checklist and deadline", "قائمة التحقق والموعد النهائي"),
    "NabdhWorkspaceChooseDeadline": ("Choose deadline", "اختيار الموعد النهائي"),
    "NabdhWorkspaceClearDeadline": ("Clear deadline", "مسح الموعد النهائي"),
    "NabdhWorkspaceDeadline": ("Due %1$s", "الموعد النهائي %1$s"),
    "NabdhWorkspaceChecklistLimit": ("Use up to %1$d checklist items.", "أدخل حتى %1$d عنصرًا في قائمة التحقق."),
    "NabdhDigestMention": ("Mention", "إشارة"),
    "NabdhDigestReply": ("Reply", "رد"),
}
for index, locale in enumerate(("values", "values-ar")):
    entries = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>'
                         for key, value in strings.items())
    (root / "res" / locale / "nabdh_roadmap_batch_three.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + entries + '\n</resources>\n',
        encoding="utf-8")
print("PASS: batch three reminders and native entries installed")
