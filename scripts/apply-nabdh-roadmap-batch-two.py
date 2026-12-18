#!/usr/bin/env python3
"""Extend Telegram's native downloads, local search and contacts in v1.5."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
java = root / "java/org/telegram"
templates = Path(__file__).resolve().parents[1] / "overlay/java"


def edit(relative, *replacements):
    path = java / relative
    source = path.read_text()
    for old, new in replacements:
        if source.count(old) != 1:
            raise SystemExit(f"{relative}: expected one native anchor: {old[:110]}")
        source = source.replace(old, new, 1)
    path.write_text(source)


for name, folder in (("NabdhSearchText", "messenger"), ("NabdhSmartContacts", "ui"),
                     ("NabdhDownloadFilters", "ui/Components")):
    (java / folder / f"{name}.java").write_text((templates / f"{name}.java").read_text())

anchor = "                } else if (id == sort_button) {"
menu = "        final SimpleActionBarMenu menu = simpleActionBar.createMenu();"
edit("ui/ContactsActivity.java",
     (anchor, """                } else if (id == 11010 && !onlyUsers && !returnAsResult && !createSecretChat) {
                    NabdhSmartContacts.show(ContactsActivity.this);
""" + anchor),
     (menu, menu + """
        if (!onlyUsers && !returnAsResult && !createSecretChat) {
            menu.addItem(11010, R.drawable.msg_contacts)
                    .setContentDescription(NabdhStrings.get(context, R.string.NabdhSmartContacts));
        }"""))

anchor = "                } else if (id == NABDH_QUICK_REPLIES) {"
menu = "            translateItem = headerItem.lazilyAddSubItem(translate, R.drawable.msg_translate, LocaleController.getString(R.string.TranslateMessage));"
edit("ui/ChatActivity.java",
     (anchor, """                } else if (id == 11010 && currentUser != null && !isSecretChat()) {
                    NabdhSmartContacts.open(ChatActivity.this, currentUser.id);
""" + anchor),
     (menu, """            if (chatMode == MODE_DEFAULT && !isSecretChat() && currentUser != null
                    && getContactsController().isContact(currentUser.id)) {
                headerItem.lazilyAddSubItem(11010, R.drawable.msg_contacts,
                        NabdhStrings.get(context, R.string.NabdhSmartContacts));
            }
""" + menu))

path = java / "messenger/MessagesStorage.java"
source = path.read_text()
start = source.index("    public void localSearch(int dialogsType")
end = source.index("\n    public ", start + 20)
search = source[start:end]
old = 'name.startsWith(q) || name.contains(" " + q) || tName != null && (tName.startsWith(q) || tName.contains(" " + q))'
if search.count(old) != 5:
    raise SystemExit("Local dialogs search anchors changed")
search = search.replace(old, old + " || NabdhSearchText.wordStartsWith(name, q)")
path.write_text(source[:start] + search + source[end:])

anchor = "    private String initialSearchString;"
start = "        } else if (initialSearchString != null) {"
edit("ui/DialogsActivity.java", (anchor, anchor + """
    private boolean nabdhOpenDownloads;

    void openNabdhDownloadsOnCreate() {
        nabdhOpenDownloads = true;
    }"""),
     (start, """        } else if (nabdhOpenDownloads) {
            showSearch(true, true, false, true);
""" + start))

edit("ui/Components/FragmentSearchField.java",
     ("    private final ImageView searchIcon;", """    private final ImageView searchIcon;

    private boolean nabdhBackEnabled;

    public void setNabdhBackAction(Runnable goBack) {
        nabdhBackEnabled = true;
        searchIcon.setImageResource(R.drawable.ic_ab_back);
        FragmentFloatingButton.setAnimatedVisibility(searchIcon, 1f);
        searchIcon.setScaleX(LocaleController.isRTL ? -1 : 1);
        searchIcon.setLayoutParams(LayoutHelper.createFrame(48, 40,
                Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT)));
        searchIcon.setContentDescription(LocaleController.getString(R.string.AccDescrGoBack));
        searchIcon.setOnClickListener(view -> goBack.run());
    }"""),
     ("            FragmentFloatingButton.setAnimatedVisibility(searchIcon, factor);",
      "            if (!nabdhBackEnabled) FragmentFloatingButton.setAnimatedVisibility(searchIcon, factor);"))
edit("ui/DialogsActivity.java",
     ("        fragmentSearchField.setPadding(dp(4), dp(4), dp(4), dp(4));",
      """        if (nabdhOpenDownloads) {
            fragmentSearchField.setNabdhBackAction(this::finishFragment);
        }
        fragmentSearchField.setPadding(dp(4), dp(4), dp(4), dp(4));"""),
     ("            fragmentSearchField.editText.clearFocus();\n            fragmentSearchFieldWatcher.toggleSearch(false);",
      """            fragmentSearchField.editText.clearFocus();
            if (!nabdhOpenDownloads) fragmentSearchFieldWatcher.toggleSearch(false);"""),
     ("        } else if (animatorSearchVisible.getValue()) {\n            if (invoked) {",
      """        } else if (nabdhOpenDownloads) {
            return super.onBackPressed(invoked);
        } else if (animatorSearchVisible.getValue()) {
            if (invoked) {"""))

route = '        } else if (featureId == 501 || featureId == 503) {'
edit("ui/NabdhGramFeatureCategoryActivity.java",
     (route, """        } else if (featureId == 501 || featureId == 503) {
            if (featureId == 501) {
                nabdhV1Button(context, content, R.string.NabdhDownloadCenter, () -> {
                    DialogsActivity downloads = new DialogsActivity(null);
                    downloads.setCurrentAccount(getCurrentAccount());
                    downloads.openNabdhDownloadsOnCreate();
                    presentFragment(downloads);
                });
                nabdhV1Button(context, content, R.string.NabdhFileFinder, () -> {
                    DialogsActivity search = new DialogsActivity(null);
                    search.setCurrentAccount(getCurrentAccount());
                    search.setInitialSearchString("");
                    search.setInitialSearchType(org.telegram.ui.Adapters.FiltersView.FILTER_TYPE_FILES);
                    presentFragment(search);
                });
            }"""))

anchor = "    private final int currentAccount;"
path = java / "ui/Components/SearchDownloadsContainer.java"
source = path.read_text()
source = source.replace("AccountInstance.getInstance(UserConfig.selectedAccount).getFileLoader()",
                        "AccountInstance.getInstance(currentAccount).getFileLoader()")
source = source.replace("MessagesController.getInstance(UserConfig.selectedAccount)", "MessagesController.getInstance(currentAccount)")
path.write_text(source)
anchor_menu = "view -> DownloadsInfoBottomSheet.show(parentActivity, parentFragment)"
edit("ui/Components/SearchDownloadsContainer.java",
     (anchor, anchor + """
    private int nabdhDownloadCategory;

    private void nabdhDownloadOptions() {
        if (parentActivity == null || parentFragment == null) return;
        CharSequence[] choices = NabdhDownloadFilters.labels(getContext());
        parentFragment.showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(parentActivity,
                parentFragment.getResourceProvider()).setTitle(
                        org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhDownloadCenter))
                .setItems(choices, (dialog, which) -> {
                    if (which == choices.length - 1) {
                        AndroidUtilities.runOnUIThread(() -> DownloadsInfoBottomSheet.show(parentActivity, parentFragment));
                    } else {
                        nabdhDownloadCategory = which;
                        update(true);
                    }
                }).create());
    }"""),
     (anchor_menu, "view -> nabdhDownloadOptions()"),
     ("        if (TextUtils.isEmpty(searchQuery) || isEmptyDownloads()) {",
      "        if ((TextUtils.isEmpty(searchQuery) && nabdhDownloadCategory == NabdhDownloadFilters.ALL) || isEmptyDownloads()) {"),
     ("            String q = searchQuery.toLowerCase();",
      """            String query = searchQuery == null ? "" : searchQuery;
            final int category = nabdhDownloadCategory;
            String q = category + ":" + query;"""),
     ("                ArrayList<MessageObject> currentLoadingFilesRes = new ArrayList<>();",
      """                java.util.HashSet<String> seen = new java.util.HashSet<>();
                ArrayList<MessageObject> currentLoadingFilesRes = new ArrayList<>();"""),
     ("""                    final String filename = FileLoader.getDocumentFileName(currentLoadingFilesTmp.get(i).getDocument());
                    if (filename != null && filename.toLowerCase().contains(q)) {""",
      """                    if (NabdhDownloadFilters.matches(currentLoadingFilesTmp.get(i), query, category, seen)) {"""),
     ("""                    final String documentName = FileLoader.getDocumentFileName(recentLoadingFilesTmp.get(i).getDocument());
                    if (documentName != null && documentName.toLowerCase().contains(q)) {""",
      """                    if (NabdhDownloadFilters.matches(recentLoadingFilesTmp.get(i), query, category, seen)) {"""),
     ("                            emptyView.subtitle.setText(LocaleController.getString(R.string.SearchEmptyViewFilteredSubtitle2));",
      """                            emptyView.subtitle.setText(category == NabdhDownloadFilters.ALL
                                    ? LocaleController.getString(R.string.SearchEmptyViewFilteredSubtitle2)
                                    : org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhDownloadsReset));
                            emptyView.subtitle.setOnClickListener(category == NabdhDownloadFilters.ALL ? null : view -> {
                                nabdhDownloadCategory = NabdhDownloadFilters.ALL;
                                update(true);
                            });"""),
     ("                    String header = LocaleController.getString(R.string.Downloading);",
      """                    graySectionCell.setOnLongClickListener(v -> {
                        nabdhDownloadOptions();
                        return true;
                    });
                    String header = LocaleController.getString(R.string.Downloading);"""),
     ("                } else if (position == recentFilesHeader) {\n                    graySectionCell.setText",
      """                } else if (position == recentFilesHeader) {
                    graySectionCell.setOnLongClickListener(null);
                    graySectionCell.setText"""),
     ("        recyclerListView.setOnItemLongClickListener((view, position) -> {",
      """        recyclerListView.setOnItemLongClickListener((view, position) -> {
            if (position == downloadingFilesHeader || position == recentFilesHeader) {
                nabdhDownloadOptions();
                return true;
            }"""),
     ("                        messageObject.setQuery(searchQuery);\n                        currentLoadingFilesRes.add(messageObject);",
      "                        messageObject.setQuery(query);\n                        currentLoadingFilesRes.add(messageObject);"),
     ("                        messageObject.setQuery(searchQuery);\n                        recentLoadingFilesRes.add(messageObject);",
      "                        messageObject.setQuery(query);\n                        recentLoadingFilesRes.add(messageObject);"))

strings = {
    "NabdhDownloadCenter": ("Download Center", "مركز التنزيلات"),
    "NabdhDownloadsAll": ("All downloads", "كل التنزيلات"),
    "NabdhDownloadsDocuments": ("Documents", "المستندات"),
    "NabdhDownloadsVideo": ("Video", "الفيديو"),
    "NabdhDownloadsAudio": ("Audio", "الصوت"),
    "NabdhDownloadsImages": ("Images", "الصور"),
    "NabdhDownloadsUnique": ("Hide repeated file references", "إخفاء مراجع الملفات المكررة"),
    "NabdhDownloadsReset": ("Clear category filter", "مسح تصفية الفئة"),
    "NabdhDownloadsStorage": ("Download settings and storage", "إعدادات التنزيل والتخزين"),
    "NabdhFileFinder": ("Find files in chats", "البحث عن ملفات في المحادثات"),
    "NabdhSmartContacts": ("Smart Contacts", "جهات الاتصال الذكية"),
    "NabdhContactsFavorites": ("Favorites", "المفضلة"),
    "NabdhContactsFavorite": ("Favorite contact", "جهة اتصال مفضلة"),
    "NabdhContactsSaved": ("Saved categories and notes", "الفئات والملاحظات المحفوظة"),
    "NabdhContactsFind": ("Find a contact by name or category", "البحث عن جهة اتصال بالاسم أو الفئة"),
    "NabdhContactsEmpty": ("No contacts match this view.", "لا توجد جهات اتصال مطابقة."),
    "NabdhContactsNote": ("Encrypted note on this device", "ملاحظة مشفّرة على هذا الجهاز"),
    "NabdhContactsFollowUp": ("Open chat to follow up", "فتح المحادثة للمتابعة"),
    "NabdhContactsSaveError": ("The contact record could not be opened or saved.", "تعذّر فتح سجل جهة الاتصال أو حفظه."),
}
for index, locale in enumerate(("values", "values-ar")):
    entries = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>'
                         for key, value in strings.items())
    (root / "res" / locale / "nabdh_roadmap_batch_two.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + entries + '\n</resources>\n')
print("PASS: v1.5 downloads, Arabic search and local contact tools integrated")
