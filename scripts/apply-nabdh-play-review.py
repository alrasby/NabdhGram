#!/usr/bin/env python3
"""Add the Play demo entry to the pinned welcome screen and install local samples."""
import os
import re
from pathlib import Path
from xml.sax.saxutils import escape
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo
from urllib.parse import urlsplit
import sys

sandbox_url = os.environ.get("NABDH_PLAY_REVIEW_SANDBOX_URL", "").strip()
if sandbox_url:
    endpoint = urlsplit(sandbox_url)
    if (endpoint.scheme != "https" or not re.fullmatch(r"(?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,}", endpoint.netloc)
            or endpoint.path not in ("", "/") or endpoint.query or endpoint.fragment):
        raise SystemExit("Review sandbox requires an HTTPS origin without credentials, port, path, or query")
    sandbox_url = f"https://{endpoint.netloc.lower()}/"

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"
intro = ui / "IntroActivity.java"
source = intro.read_text(encoding="utf-8")

def replace(old, new):
    global source
    if source.count(old) != 1:
        raise SystemExit(f"Play demo: expected one pinned anchor for {old[:100]!r}")
    source = source.replace(old, new, 1)

replace("    private TextView startMessagingButton;", """    private TextView startMessagingButton;
    private TextView nabdhDemoButton;""")
anchor = "                y -= dp(30);"
replace(anchor, """                if (nabdhDemoButton != null) {
                    int demoX = (getMeasuredWidth() - nabdhDemoButton.getMeasuredWidth()) / 2;
                    int demoY = y + startMessagingButton.getMeasuredHeight() + dp(2);
                    nabdhDemoButton.layout(demoX, demoY, demoX + nabdhDemoButton.getMeasuredWidth(),
                            demoY + nabdhDemoButton.getMeasuredHeight());
                }
""" + anchor)
anchor = "        bottomPages = new BottomPagesView(context, viewPager, 6);"
replace(anchor, """        if (NabdhReviewDemoActivity.isAvailable(context)) {
            frameContainerView.setMinimumHeight(dp(640));
            nabdhDemoButton = new TextView(context);
            boolean sandbox = NabdhReviewSandboxActivity.isConfigured(context);
            nabdhDemoButton.setText(NabdhStrings.get(context,
                    sandbox ? R.string.NabdhReviewSandboxTitle : R.string.NabdhDemoOpen));
            nabdhDemoButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            nabdhDemoButton.setGravity(Gravity.CENTER);
            nabdhDemoButton.setPadding(dp(12), dp(2), dp(12), dp(2));
            nabdhDemoButton.setMinHeight(dp(48));
            nabdhDemoButton.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            nabdhDemoButton.setBackground(Theme.getSelectorDrawable(false));
            nabdhDemoButton.setFocusable(true);
            nabdhDemoButton.setOnClickListener(view -> presentFragment(sandbox
                    ? new NabdhReviewSandboxActivity() : new NabdhReviewDemoActivity()));
            frameContainerView.addView(nabdhDemoButton, LayoutHelper.createFrame(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 16, 0, 16, 0));
        }
""" + anchor)
intro.write_text(source, encoding="utf-8")
overlays = Path(__file__).resolve().parents[1] / "overlay/java"
for name in ("NabdhReviewDemoActivity.java", "NabdhReviewSandboxActivity.java"):
    (ui / name).write_bytes((overlays / name).read_bytes())

translations = {
    "NabdhReviewSandboxTitle": ("Reviewer access", "دخول المراجع"),
    "NabdhDemoOpen": ("Try demo", "جرّب العرض"),
    "NabdhDemoTitle": ("NabdhGram demo", "عرض نبض جرام"),
    "NabdhDemoScope": (
        "Explore sample content without a Telegram account. Messaging and calls require Telegram sign-in.",
        "استكشف محتوى تجريبيًا دون حساب Telegram. تتطلب المراسلة والمكالمات تسجيل الدخول إلى Telegram."),
    "NabdhDemoChat": ("Sample chat · Project team", "محادثة نموذجية · فريق المشروع"),
    "NabdhDemoMessages": (
        "Maya · 09:10: The draft is ready.\\nOmar · 09:12: Please review the draft before Thursday.\\nMaya · 09:20: We agreed to publish the summary on Friday.",
        "مايا · 09:10: المسودة جاهزة.\\nعمر · 09:12: يرجى مراجعة المسودة قبل الخميس.\\nمايا · 09:20: تم الاتفاق على نشر الملخص يوم الجمعة."),
    "NabdhDemoRecap": ("Catch Me Up · Sample recap", "ملخص الرسائل · مثال"),
    "NabdhDemoFiles": ("File Guardian · Sample files", "حارس الملفات · ملفات نموذجية"),
    "NabdhDemoPickSample": ("Choose a file to inspect its header.", "اختر ملفًا لفحص ترويسته."),
    "NabdhDemoZip": ("Inspect sample.zip", "افحص sample.zip"),
    "NabdhDemoMismatch": ("Inspect sample.png", "افحص sample.png"),
    "NabdhDemoSampleError": ("Sample file unavailable.", "تعذّر فتح الملف النموذجي."),
}
for i, locale in enumerate(("values", "values-ar")):
    lines = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    if i == 0:
        lines.append(f'    <string name="NabdhReviewSandboxUrl" translatable="false">{escape(sandbox_url)}</string>')
    lines += [f'    <string name="{name}">{escape(value[i])}</string>'
              for name, value in translations.items()]
    (root / "res" / locale / "nabdh_review.xml").write_text(
        "\n".join(lines + ["</resources>", ""]), encoding="utf-8")

with ZipFile(root / "assets" / "nabdh-review-sample.zip", "w") as sample:
    sample.writestr(ZipInfo("meeting-notes.txt"), "Sample meeting notes for NabdhGram.\n",
                   compress_type=ZIP_DEFLATED)
print("PASS: Play welcome demo entry, bilingual resources and offline sample installed")
