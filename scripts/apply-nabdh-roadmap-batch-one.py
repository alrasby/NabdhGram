#!/usr/bin/env python3
"""Integrate the first v1.5 batch with Telegram's composer and forward sheet."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
ui = root / "java/org/telegram/ui"


def replace_once(text, anchor, replacement):
    if text.count(anchor) != 1:
        raise SystemExit(f"Batch one upstream anchor changed: {anchor[:125]}")
    return text.replace(anchor, replacement, 1)


chat = ui / "ChatActivity.java"
source = chat.read_text()
anchor = "    private static final int NABDH_V1_MESSAGE_TOOLS = 11000;"
source = replace_once(source, anchor, anchor + """
    private static final int NABDH_TRANSLATE_DRAFT = 11001;
    private static final int NABDH_QUICK_REPLIES = 11002;
    private static final int NABDH_FORWARD_PRO = 11003;
    private static final int NABDH_READ_TRANSLATION = 11004;
    private final NabdhChatReadingTranslation nabdhReading = new NabdhChatReadingTranslation(this);
    private TranslateButton nabdhReadingBar;

    void nabdhUpdateReadingShortcut() {
        if (contentView != null && getContext() != null) updateTopPanel(false);
    }

    private void createNabdhReadingBar() {
        if (nabdhReadingBar != null || topPanelLayout == null) return;
        Context context = getContext();
        if (context == null) return;
        nabdhReadingBar = new TranslateButton(context, this, themeDelegate) {
            @Override protected void onButtonClick() { nabdhReading.toggleReading(); }
            @Override protected void onMenuClick() { nabdhReading.show(); }
            @Override protected void onCloseClick() { nabdhReading.show(); }
            @Override public void updateText() { setNabdhReadingLabel(nabdhReading.barLabel()); }
        };
        topPanelLayout.addView(nabdhReadingBar,
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, Gravity.LEFT | Gravity.BOTTOM));
        topPanelLayout.setPriority(nabdhReadingBar, 12);
        topPanelLayout.setDebugName(nabdhReadingBar, "Nabdh translation");
    }
""")
anchor = "                } else if (id == translate) {"
source = replace_once(source, anchor, """                } else if (id == NABDH_TRANSLATE_DRAFT) {
                    NabdhDraftTools.translate(ChatActivity.this);
                } else if (id == NABDH_READ_TRANSLATION) {
                    nabdhReading.show();
                } else if (id == NABDH_QUICK_REPLIES) {
                    NabdhDraftTools.smartReplies(ChatActivity.this);
""" + anchor)
anchor = "            updateTranslateItemVisibility();\n            if (currentChat != null"
source = replace_once(source, anchor, """            updateTranslateItemVisibility();
            if (chatMode == MODE_DEFAULT && !isSecretChat()) {
                headerItem.lazilyAddSubItem(NABDH_READ_TRANSLATION, R.drawable.msg_translate,
                        NabdhStrings.get(context, R.string.NabdhReadTitle));
                headerItem.lazilyAddSubItem(NABDH_TRANSLATE_DRAFT, R.drawable.msg_translate,
                        NabdhStrings.get(context, R.string.NabdhDraftTranslate));
                headerItem.lazilyAddSubItem(NABDH_QUICK_REPLIES, R.drawable.msg_msgbubble3,
                        NabdhStrings.get(context, R.string.NabdhQuickReplies));
            }
            if (currentChat != null""")
anchor = "                public void onShowSubMenu() {\n                    updateScrimSourceBitmap();"
source = replace_once(source, anchor, anchor + """
                    if (chatMode == MODE_DEFAULT && !isSecretChat()) {
                        headerItem.setSubItemShown(NABDH_READ_TRANSLATION, nabdhReading.canShow());
                        boolean available = NabdhDraftTools.available(ChatActivity.this);
                        headerItem.setSubItemShown(NABDH_TRANSLATE_DRAFT, available);
                        headerItem.setSubItemShown(NABDH_QUICK_REPLIES, available);
                    }""")
anchor = "            case NABDH_V1_MESSAGE_TOOLS:"
source = replace_once(source, anchor, """            case NABDH_FORWARD_PRO: {
                if (isPeerNoForwards() || currentAccount != UserConfig.selectedAccount) break;
                ArrayList<MessageObject> messages = new ArrayList<>();
                if (selectedObjectGroup != null) messages.addAll(selectedObjectGroup.messages);
                else messages.add(selectedObject);
                for (MessageObject message : messages) {
                    if (!message.canForwardMessage() || message.isEphemeral()
                            || message.type == MessageObject.TYPE_PAID_MEDIA) return;
                }
                if (getMessagesController().isFrozen()) {
                    AccountFrozenAlert.show(currentAccount);
                    break;
                }
                showDialog(new ShareAlert(getContext(), this, messages, null, null,
                        ChatObject.isChannel(currentChat), null, null, false, false,
                        false, null, getResourceProvider()) {
                    @Override
                    protected void onSend(LongSparseArray<TLRPC.Dialog> recipients, int count,
                                          TLRPC.TL_forumTopic topic, boolean showToast) {
                        createUndoView();
                        if (undoView == null || !showToast) return;
                        if (recipients.size() == 1) {
                            undoView.showWithAction(recipients.keyAt(0), UndoView.ACTION_FWD_MESSAGES,
                                    count, topic, null, null);
                        } else {
                            undoView.showWithAction(0, UndoView.ACTION_FWD_MESSAGES,
                                    count, recipients.size(), null, null);
                        }
                    }
                });
                break;
            }
""" + anchor)
anchor = """                    options.add(OPTION_FORWARD);
                    icons.add(R.drawable.msg_forward);
                }"""
source = replace_once(source, anchor, """                    options.add(OPTION_FORWARD);
                    icons.add(R.drawable.msg_forward);
                    if (chatMode == MODE_DEFAULT && selectedObject.canForwardMessage()
                            && !selectedObject.isEphemeral() && selectedObject.type != MessageObject.TYPE_PAID_MEDIA) {
                        items.add(NabdhStrings.get(getContext(), R.string.NabdhForwardPro));
                        options.add(NABDH_FORWARD_PRO);
                        icons.add(R.drawable.msg_forward);
                    }
                }""")
anchor = "        translateButton = null;"
source = replace_once(source, anchor, anchor + "\n        nabdhReadingBar = null;")
anchor = "    public void updateTopPanel(boolean animated) {"
source = replace_once(source, anchor, anchor + """
        if (nabdhReading.shortcutVisible() || nabdhReading.isFollowing() && nabdhReading.canShow()) {
            createTopPanel();
        }""")
anchor = "        if (showTranslate) {\n            createTranslateButton();"
source = replace_once(source, anchor, """        boolean showNabdhReading = nabdhReading.shortcutVisible()
                || nabdhReading.isFollowing() && nabdhReading.canShow();
        if (showNabdhReading) {
            createNabdhReadingBar();
            if (nabdhReadingBar != null) nabdhReadingBar.updateText();
        }
""" + anchor)
anchor = "            topPanelLayout.setViewVisible(translateButton, showTranslate, animated);"
source = replace_once(source, anchor, """            topPanelLayout.setViewVisible(nabdhReadingBar, showNabdhReading, animated);
            topPanelLayout.setViewVisible(translateButton, showTranslate && !showNabdhReading, animated);""")
anchor = "        if (chatActivityEnterView != null) {\n            chatActivityEnterView.onResume();\n        }"
source = replace_once(source, anchor, anchor + "\n        nabdhReading.onResume();")
anchor = "    public void onPause() {"
source = replace_once(source, anchor, anchor + "\n        nabdhReading.onPause();")
anchor = "                    final ChatMessageCell messageCell = (ChatMessageCell) view;\n                    MessageObject.GroupedMessages groupedMessages = getValidGroupedMessage(message);"
source = replace_once(source, anchor, "                    nabdhReading.bind(message);\n" + anchor)
anchor = "            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {\n                if (newState == RecyclerView.SCROLL_STATE_IDLE) {"
source = replace_once(source, anchor, anchor + "\n                    nabdhReading.onScrollIdle();")
anchor = "                        String toLang = TranslateAlert2.getToLanguage();\n                        int[] messageIdToTranslate"
source = replace_once(source, anchor,
    "                        String toLang = nabdhReading.translationTarget();\n                        int[] messageIdToTranslate")
anchor = "                                String toLangValue = fromLang != null && fromLang.equals(toLang) ? toLangDefault : toLang;\n                                ArrayList<TLRPC.MessageEntity> entities"
source = replace_once(source, anchor, """                                if (nabdhReading.translateSingleInline(selectedObject, messageIdToTranslate[0])) {
                                    closeMenu(false);
                                    return;
                                }
""" + anchor)
anchor = "                                TranslateAlert2 alert = TranslateAlert2.showAlert(getParentActivity(), this, currentAccount, inputPeer, messageIdToTranslate[0], selectedObject.summarized, fromLang[0],"
source = replace_once(source, anchor, """                                if (nabdhReading.translateSingleInline(selectedObject, messageIdToTranslate[0])) {
                                    closeMenu(false);
                                    return;
                                }
""" + anchor)
chat.write_text(source)

translate_button = ui / "Components/TranslateButton.java"
button_source = translate_button.read_text()
anchor = "    public void updateText() {"
button_source = replace_once(button_source, anchor, """    protected void setNabdhReadingLabel(CharSequence label) {
        textView.setText(TextUtils.concat(translateIcon, " ", label));
        textView.setContentDescription(label);
        menuView.setImageResource(R.drawable.msg_mini_customize);
        menuView.setContentDescription(org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhTranslatorTitle));
    }

""" + anchor)
translate_button.write_text(button_source)

message_object = root / "java/org/telegram/messenger/MessageObject.java"
model = message_object.read_text()
anchor = "    public boolean updateTranslation(boolean force) {"
model = replace_once(model, anchor, """    private TLRPC.TL_textWithEntities nabdhReadingTranslation;
    private TLRPC.TL_textWithEntities nabdhReadingDisplay;
    private String nabdhReadingOriginal;
    private boolean nabdhReadingShowOriginal;

    public void nabdhSetReadingTranslation(TLRPC.TL_textWithEntities value, boolean showOriginal) {
        if (messageOwner == null || (nabdhReadingTranslation == value
                && nabdhReadingShowOriginal == showOriginal
                && (value == null || TextUtils.equals(nabdhReadingOriginal, messageOwner.message)))) return;
        nabdhReadingTranslation = value;
        nabdhReadingShowOriginal = showOriginal;
        nabdhReadingOriginal = value == null ? null : messageOwner.message;
        nabdhReadingDisplay = value == null || !showOriginal ? value
                : NabdhBilingualMessage.combine(nabdhReadingOriginal, messageOwner.entities, value);
        forceUpdate = true;
        if (value == null) {
            caption = null;
            updateTranslation(true);
        } else {
            translated = false;
            summarized = false;
            if (type == TYPE_TEXT) {
                applyNewText(nabdhReadingDisplay.text);
            } else {
                caption = null;
                generateCaption();
            }
        }
    }

""" + anchor + """
        if (nabdhReadingTranslation != null) {
            if (messageOwner != null && TextUtils.equals(nabdhReadingOriginal, messageOwner.message)) return false;
            nabdhReadingTranslation = null;
            nabdhReadingDisplay = null;
            nabdhReadingOriginal = null;
            caption = null;
            force = true;
        }""")
anchor = "        if (!isMediaEmpty() && !(getMedia(messageOwner) instanceof TLRPC.TL_messageMediaGame) && !TextUtils.isEmpty(text)) {"
model = replace_once(model, anchor, """        if (nabdhReadingDisplay != null && TextUtils.equals(nabdhReadingOriginal, messageOwner.message)) {
            text = nabdhReadingDisplay.text;
            entities = nabdhReadingDisplay.entities;
        }
""" + anchor)
anchor = "    public ArrayList<TLRPC.MessageEntity> getEntities() {"
model = replace_once(model, anchor, anchor + """
        if (nabdhReadingTranslation != null && messageOwner != null
                && TextUtils.equals(nabdhReadingOriginal, messageOwner.message)) {
            return nabdhReadingDisplay.entities;
        }""")
message_object.write_text(model)

share = ui / "Components/ShareAlert.java"
source = share.read_text()
source = replace_once(source, "    private boolean showSendersName = true;",
    """    private boolean showSendersName = true;
    private boolean nabdhHideCaption;
    private String nabdhPhotoCaption;""")
source = replace_once(source, "showSendersNameView.setChecked(showSendersName = true);\n\n",
    "showSendersNameView.setChecked(showSendersName);\n\n")
anchor = "            setupThemedRadialSelectors(sendPopupLayout1, Theme.key_dialogButtonSelector, resourcesProvider);"
source = replace_once(source, anchor, """
            if (nabdhForwardAllowed() && sendingMessageObjects.stream().anyMatch(message -> message.caption != null)) {
                ActionBarMenuSubItem caption = nabdhForwardOption(R.string.NabdhForwardHideCaption, 0);
                caption.setChecked(nabdhHideCaption);
                caption.setOnClickListener(v -> {
                    nabdhHideCaption = !nabdhHideCaption;
                    nabdhPhotoCaption = null;
                    if (nabdhHideCaption) {
                        showSendersName = false;
                        showSendersNameView.setChecked(false);
                        hideSendersNameView.setChecked(true);
                    }
                    caption.setChecked(nabdhHideCaption);
                });
                sendPopupLayout1.addView(caption, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
            }
            if (nabdhEditablePhoto() != null) {
                ActionBarMenuSubItem edit = nabdhForwardOption(R.string.NabdhForwardEditCaption, 0);
                edit.setOnClickListener(v -> {
                    sendPopupWindow.dismiss();
                    nabdhEditCaption();
                });
                sendPopupLayout1.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
            }
""" + anchor)
source = replace_once(source, "                showSendersNameView.setChecked(showSendersName = true);",
    """                showSendersNameView.setChecked(showSendersName = true);
                nabdhHideCaption = false;
                nabdhPhotoCaption = null;
                sendPopupWindow.dismiss();""")
anchor = "        setupThemedRadialSelectors(sendPopupLayout2, Theme.key_dialogButtonSelector, resourcesProvider);"
source = replace_once(source, anchor, """        if (nabdhCanScheduleForward()) {
            ActionBarMenuSubItem schedule = nabdhForwardOption(R.string.NabdhForwardSchedule, R.drawable.msg_calendar2);
            schedule.setOnClickListener(v -> {
                sendPopupWindow.dismiss();
                AlertsCreator.createScheduleDatePickerDialog(getContext(), 0, (notify, date, repeat) -> {
                    if (!isDismissed() && nabdhCanScheduleForward() && repeat == 0
                            && date > ConnectionsManager.getInstance(currentAccount).getCurrentTime()) {
                        nabdhSendInternal(notify, date);
                    }
                }, resourcesProvider);
            });
            sendPopupLayout2.addView(schedule, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        }
""" + anchor)
anchor = "    protected void sendInternal(boolean withSound) {"
source = replace_once(source, anchor, """    private ActionBarMenuSubItem nabdhForwardOption(int label, int icon) {
        ActionBarMenuSubItem item = new ActionBarMenuSubItem(getContext(), false, false, true, resourcesProvider);
        item.setTextAndIcon(org.telegram.ui.NabdhStrings.get(getContext(), label), icon);
        item.setMinimumWidth(dp(196));
        if (darkTheme) item.setTextColor(getThemedColor(Theme.key_voipgroup_nameText));
        return item;
    }

    private boolean nabdhForwardAllowed() {
        if (sendingMessageObjects == null || sendingMessageObjects.isEmpty()
                || parentFragment != null && parentFragment.getCurrentAccount() != currentAccount) return false;
        MessagesController controller = MessagesController.getInstance(currentAccount);
        for (MessageObject message : sendingMessageObjects) {
            if (!message.canForwardMessage() || message.isEphemeral()
                    || message.type == MessageObject.TYPE_PAID_MEDIA
                    || controller.isPeerNoForwards(message.getDialogId())) return false;
        }
        return true;
    }

    private boolean nabdhCanScheduleForward() {
        if (!nabdhForwardAllowed() || selectedDialogs.size() == 0) return false;
        MessagesController controller = MessagesController.getInstance(currentAccount);
        for (int i = 0; i < selectedDialogs.size(); i++) {
            long peer = selectedDialogs.keyAt(i);
            if (DialogObject.isEncryptedDialog(peer) || controller.isMonoForum(peer)
                    || controller.getSendPaidMessagesStars(peer) > 0
                    || DialogObject.getMessagesStarsPrice(controller.isUserContactBlocked(peer)) > 0
                    || controller.isForum(peer) && selectedDialogTopics.get(selectedDialogs.valueAt(i)) == null) {
                return false;
            }
        }
        return true;
    }

    private MessageObject nabdhEditablePhoto() {
        if (!nabdhCanScheduleForward() || sendingMessageObjects.size() != 1) return null;
        MessageObject message = sendingMessageObjects.get(0);
        if (!message.isOutOwner() || message.isForwarded() || message.getGroupId() != 0
                || !(message.messageOwner.media instanceof TLRPC.TL_messageMediaPhoto media)
                || media.ttl_seconds != 0 || media.spoiler || !(media.photo instanceof TLRPC.TL_photo)) return null;
        MessagesController controller = MessagesController.getInstance(currentAccount);
        for (int i = 0; i < selectedDialogs.size(); i++) {
            long peer = selectedDialogs.keyAt(i);
            if (peer < 0 && !ChatObject.canSendPhoto(controller.getChat(-peer))) return null;
        }
        return message;
    }

    private void nabdhEditCaption() {
        MessageObject photo = nabdhEditablePhoto();
        if (photo == null || parentActivity == null) return;
        EditTextBoldCursor input = new EditTextBoldCursor(parentActivity);
        input.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(
                MessagesController.getInstance(currentAccount).getCaptionMaxLengthLimit())});
        input.setText(nabdhPhotoCaption == null ? photo.messageOwner.message : nabdhPhotoCaption);
        input.setMaxLines(6);
        FrameLayout field = new FrameLayout(parentActivity);
        field.addView(input, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP, 24, 0, 24, 0));
        new AlertDialog.Builder(parentActivity, resourcesProvider)
                .setTitle(org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhForwardEditCaption))
                .setMessage(org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhForwardCaptionCopy))
                .setView(field)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
                    nabdhPhotoCaption = input.getText().toString();
                    showSendersName = false;
                    nabdhHideCaption = false;
                }).show();
    }

    protected void sendInternal(boolean withSound) {
        nabdhSendInternal(withSound, 0);
    }

    private void nabdhSendInternal(boolean withSound, int scheduleDate) {
        MessageObject copyPhoto = nabdhPhotoCaption == null ? null : nabdhEditablePhoto();
        if ((nabdhPhotoCaption != null && copyPhoto == null)
                || (scheduleDate != 0 && !nabdhCanScheduleForward())) {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                    .setMessage(org.telegram.ui.NabdhStrings.get(getContext(), R.string.NabdhForwardUnavailable))
                    .setPositiveButton(LocaleController.getString(R.string.OK), null).show();
            return;
        }
        if (nabdhHideCaption && !nabdhForwardAllowed()) return;
        final String replacementCaption = nabdhPhotoCaption;""")
anchor = "key, replyTopMsg, replyTopMsg, null, true, entities, null, null, withSound, 0, 0, null, false);"
cut = source.index("    private void nabdhSendInternal")
section_end = source.index("            } else {\n                int num;", source.index("AlertsCreator.ensurePaidMessagesMultiConfirmation", cut))
source = source[:cut] + replace_once(source[cut:section_end], anchor,
    "key, replyTopMsg, replyTopMsg, null, true, entities, null, null, withSound, scheduleDate, 0, null, false);") + source[section_end:]
anchor = "                    result = SendMessagesHelper.getInstance(currentAccount).sendMessage(sendingMessageObjects, key, !showSendersName,false, withSound, 0, 0, replyTopMsg, video_timestamp, price == null ? 0 : price, monoForumPeerId, null);"
source = replace_once(source, anchor, """                    if (copyPhoto != null) {
                        TLRPC.TL_photo media = (TLRPC.TL_photo) copyPhoto.messageOwner.media.photo;
                        SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                                media, null, key, replyTopMsg, replyTopMsg, replacementCaption,
                                null, null, null, withSound, scheduleDate, 0, 0, copyPhoto, false);
                        SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                        result = 0;
                    } else {
                        result = SendMessagesHelper.getInstance(currentAccount).sendMessage(sendingMessageObjects,
                                key, !showSendersName, nabdhHideCaption, withSound, scheduleDate, 0,
                                replyTopMsg, video_timestamp, price == null ? 0 : price, monoForumPeerId, null);
                    }""")
source = replace_once(source, "selectedDialogs.valueAt(0)) : null, !hadPaid);",
    "selectedDialogs.valueAt(0)) : null, !hadPaid && scheduleDate == 0);")
share.write_text(source)

template = Path(__file__).resolve().parents[1] / "overlay/java/NabdhDraftTools.java"
(ui / template.name).write_text(template.read_text())
reader = template.with_name("NabdhChatReadingTranslation.java")
(ui / reader.name).write_text(reader.read_text())
display = template.with_name("NabdhBilingualMessage.java")
(message_object.parent / display.name).write_text(display.read_text())
settings = template.with_name("NabdhTranslationSettingsActivity.java")
(ui / settings.name).write_text(settings.read_text())
language_settings = ui / "LanguageSelectActivity.java"
language_source = language_settings.read_text()
anchor = "        listView.setOnItemClickListener((view, position) -> {"
language_source = replace_once(language_source, anchor, anchor + """
            if (position == 0 && listView.getAdapter() == listAdapter) {
                NabdhTranslationSettingsActivity settings = new NabdhTranslationSettingsActivity();
                settings.setCurrentAccount(currentAccount);
                presentFragment(settings);
                return;
            }""")
language_source = replace_once(language_source, "                int count = 0;", "                int count = 1;")
anchor = "            final int position = i;\n            if (search) {\n                return VIEW_TYPE_LANGUAGE;\n            } else {"
language_source = replace_once(language_source, anchor, anchor + """
                if (i-- == 0) return VIEW_TYPE_SETTINGS_2;""")
language_source = replace_once(language_source, "header.setText(position == 0 &&", "header.setText(position == 1 &&")
anchor = "                    settingsCell.updateRTL();\n//                    if (translationModels != null) {"
language_source = replace_once(language_source, anchor, """                    settingsCell.updateRTL();
                    settingsCell.setText(NabdhStrings.get(mContext, R.string.NabdhTranslatorTitle), false);
//                    if (translationModels != null) {""")
language_source = replace_once(language_source,
    "        return getMessagesController().getTranslateController().isFeatureAvailable();",
    """        if (NabdhTranslationSettingsActivity.hasChatReadingProvider(currentAccount)) {
            return org.telegram.messenger.MessagesController.getMainSettings(currentAccount)
                    .getBoolean(NabdhTranslationSettingsActivity.ENTIRE_CHAT, true);
        }
        return getMessagesController().getTranslateController().isFeatureAvailable();""")
anchor = "                        if (value && !getUserConfig().isPremium()) {"
language_source = replace_once(language_source, anchor, """                        if (NabdhTranslationSettingsActivity.hasChatReadingProvider(currentAccount)) {
                            NabdhTranslationSettingsActivity.setEntireChatEnabled(currentAccount, value);
                        } else if (value && !getUserConfig().isPremium()) {""")
anchor = "                        getMessagesController().getTranslateController().setChatTranslateEnabled(value);"
language_source = replace_once(language_source, anchor, """                        if (!NabdhTranslationSettingsActivity.hasChatReadingProvider(currentAccount)) {
                            getMessagesController().getTranslateController().setChatTranslateEnabled(value);
                        }""")
anchor = "getMessagesController().isTranslationsAutoEnabled() && !getMessagesController().premiumFeaturesBlocked()"
if language_source.count(anchor) != 2:
    raise SystemExit("LanguageSelectActivity: changed whole-chat row anchors")
language_source = language_source.replace(anchor, "NabdhTranslationSettingsActivity.hasChatReadingProvider(currentAccount) || (" + anchor + ")")
language_source = replace_once(language_source,
    "cell.setCheckBoxIcon(!getUserConfig().isPremium() ? R.drawable.permission_locked : 0);",
    """cell.setCheckBoxIcon(!NabdhTranslationSettingsActivity.hasChatReadingProvider(currentAccount) && !getUserConfig().isPremium()
                                ? R.drawable.permission_locked : 0);""")
language_settings.write_text(language_source)

strings = {
    "NabdhDraftTranslate": ("Translate draft", "ترجمة المسودة"),
    "NabdhDraftEmpty": ("Write a message first.", "اكتب رسالة أولًا."),
    "NabdhDraftDisclosure": ("Send this draft to Telegram to translate it into %1$s. You can review the translation before using it.",
                              "أرسل هذه المسودة إلى تيليجرام لترجمتها إلى %1$s. يمكنك مراجعة الترجمة قبل استخدامها."),
    "NabdhReadTranslation": ("Translate as I scroll", "ترجمة أثناء التمرير"),
    "NabdhReadFollowing": ("Translate visible messages", "ترجمة الرسائل الظاهرة"),
    "NabdhReadTitle": ("Chat translation", "ترجمة المحادثة"),
    "NabdhTranslatorTitle": ("Translator", "المترجم"),
    "NabdhTranslatorEngine": ("Default engine", "محرك الترجمة الافتراضي"),
    "NabdhTranslatorLocalPersonal": ("On-device for personal text", "على الجهاز للنص الشخصي"),
    "NabdhTranslatorShortcut": ("Show translation bar in chats", "إظهار شريط الترجمة في المحادثات"),
    "NabdhTranslatorType": ("Single-message display", "عرض ترجمة الرسالة الواحدة"),
    "NabdhTranslatorInline": ("Inside the message", "داخل الرسالة"),
    "NabdhTranslatorSheet": ("In a separate panel", "في نافذة منفصلة"),
    "NabdhTranslatorProvider": ("Chat translation provider", "مزود ترجمة المحادثات"),
    "NabdhTranslatorDeviceProvider": ("Google ML Kit · On device", "Google ML Kit · على الجهاز"),
    "NabdhTranslatorDeviceInfo": ("Chat text stays on this device. Install both language packs. Select the source language manually if automatic detection gets it wrong.",
                                  "يبقى نص المحادثة على جهازك. نزّل حزمتي اللغة، واختر لغة المصدر يدويًا إذا أخطأ الكشف التلقائي."),
    "NabdhTranslatorDeviceSkipped": ("No eligible text matched the selected languages.",
                                     "لم يُعثر على نص مؤهّل يطابق اللغات المحددة."),
    "NabdhTranslatorDeviceUnsupported": ("Google ML Kit does not support offline translation for one of these languages. Choose Telegram translation if available.",
                                         "إحدى هذه اللغات غير مدعومة في الترجمة المحلية عبر Google ML Kit. يمكنك اختيار ترجمة تيليجرام إذا كانت متاحة."),
    "NabdhTranslatorDevicePacksMissing": ("A language pack is missing. Install the source and target packs in Manage language downloads, then try again.",
                                          "توجد حزمة لغة مفقودة. نزّل حزمتي المصدر والوجهة من إدارة تنزيل اللغات ثم أعد المحاولة."),
    "NabdhTranslatorDeviceDetectionFailed": ("The device could not identify the language of this text.",
                                             "تعذّر على الجهاز التعرّف على لغة هذا النص."),
    "NabdhTranslatorDeviceFailed": ("On-device translation failed. Check your language packs and try again.",
                                     "تعذّرت الترجمة على الجهاز. تحقّق من حزم اللغات ثم أعد المحاولة."),

    "NabdhTranslatorTarget": ("Default translation language", "لغة الترجمة الافتراضية"),
    "NabdhTranslatorDefault": ("App default", "الافتراضية"),
    "NabdhTranslatorAuto": ("Auto-translate", "الترجمة التلقائية"),
    "NabdhTranslatorAutoOff": ("Never", "أبدًا"),
    "NabdhTranslatorAutoEligible": ("In all eligible chats", "في كل المحادثات المؤهلة"),
    "NabdhTranslatorKeepFormatting": ("Keep translated text formatting", "الاحتفاظ بتنسيق النص المترجم"),
    "NabdhTranslatorRememberChat": ("Resume translation in chats where I enabled it",
                                      "استئناف الترجمة في المحادثات التي فعّلتها فيها"),
    "NabdhTranslatorEntireChatDisabled": ("Enable Translate Entire Chat in Language settings first.",
                                            "فعّل ترجمة المحادثات بأكملها من إعدادات اللغة أولًا."),
    "NabdhTranslatorDescription": ("Telegram translates eligible posts and captions through its service. Google ML Kit translates on this device using installed language packs.",
                                   "يترجم تيليجرام المنشورات والتعليقات المؤهلة عبر خدمته. يترجم Google ML Kit على جهازك باستخدام حزم اللغات المثبّتة."),
    "NabdhReadEngineTelegram": ("Telegram translation", "ترجمة تيليجرام"),
    "NabdhReadEngineLocal": ("Local translation", "الترجمة المحلية"),
    "NabdhReadOpenLocal": ("Translate personal text", "ترجمة نص شخصي"),
    "NabdhReadLocalScope": ("Choose the languages, then enter personal text you authored independently of Telegram.",
                            "اختر اللغتين ثم أدخل نصًا شخصيًا ألّفته بصورة مستقلة عن تيليجرام."),
    "NabdhReadTelegramUnavailable": ("Telegram translation is unavailable for this account.",
                                      "ترجمة تيليجرام غير متاحة لهذا الحساب."),
    "NabdhReadFrom": ("From language", "لغة المصدر"),
    "NabdhReadTo": ("To language", "الترجمة إلى"),
    "NabdhReadAuto": ("Detect automatically", "اكتشاف تلقائي"),
    "NabdhReadExplain": ("While enabled, Telegram translates text as it comes into view and shows it in the chat. The source choice filters messages by detected language.",
                         "عند التفعيل يترجم تيليجرام النص عند ظهوره أثناء التمرير ويعرضه في المحادثة. يحدد اختيار لغة المصدر الرسائل حسب اللغة المكتشفة."),
    "NabdhReadOriginal": ("Show original text", "عرض النص الأصلي"),
    "NabdhReadDisplay": ("Show in message bubble", "العرض داخل فقاعة الرسالة"),
    "NabdhReadDisplayTranslation": ("Translation only", "الترجمة فقط"),
    "NabdhReadDisplayBoth": ("Original and translation", "النص الأصلي والترجمة"),
    "NabdhReadShowShortcut": ("Show translation shortcut", "إظهار اختصار الترجمة"),
    "NabdhReadHideShortcut": ("Hide translation shortcut", "إخفاء اختصار الترجمة"),
    "NabdhReadNoSource": ("No visible messages match the selected source language.", "لا توجد رسائل ظاهرة تطابق لغة المصدر المختارة."),
    "NabdhReadSameLanguage": ("Choose a different target language.", "اختر لغة هدف مختلفة."),
    "NabdhReadDetectorUnavailable": ("Language filtering is unavailable on this device. Automatic detection by Telegram is available.", "تصفية لغة المصدر غير متاحة على هذا الجهاز. يمكنك استخدام الكشف التلقائي من تيليجرام."),
    "NabdhTranslatorWaitingForPosts": ("Waiting for translatable posts", "بانتظار منشورات قابلة للترجمة"),
    "NabdhReadTranslationChanged": ("The visible messages changed. Open Translate again.", "تغيّرت الرسائل الظاهرة. افتح الترجمة مرة أخرى."),
    "NabdhDraftLanguage": ("Draft translation language", "لغة ترجمة المسودة"),
    "NabdhDraftTooLong": ("The translation exceeds the message limit.", "الترجمة تتجاوز طول الرسالة المسموح."),
    "NabdhDraftUse": ("Use in draft", "استخدام في المسودة"),
    "NabdhDraftLanguagePair": ("%1$s → %2$s", "%1$s ← %2$s"),
    "NabdhQuickReplies": ("Smart replies", "الردود السريعة"),
    "NabdhReplyAdd": ("Add reply", "إضافة رد"),
    "NabdhReplyEdit": ("Edit reply", "تعديل الرد"),
    "NabdhReplyShortcut": ("Shortcut without /", "الاختصار بدون /"),
    "NabdhReplyCategory": ("Category (optional)", "الفئة (اختياري)"),
    "NabdhReplyText": ("Reply text", "نص الرد"),
    "NabdhReplyShortcutError": ("Use a unique shortcut with letters, numbers, hyphens or underscores.",
                                 "استخدم اختصارًا مختلفًا من الحروف أو الأرقام أو الشرطات."),
    "NabdhReplyTooLong": ("This reply would make the draft too long.", "إضافة الرد ستتجاوز طول الرسالة المسموح."),
    "NabdhReplyLimit": ("Delete a saved reply before adding another.", "احذف ردًا محفوظًا قبل إضافة رد آخر."),
    "NabdhForwardPro": ("Forward Pro", "إعادة توجيه متقدمة"),
    "NabdhForwardHideCaption": ("Hide captions", "إخفاء التعليقات"),
    "NabdhForwardEditCaption": ("Edit photo caption", "تعديل تعليق الصورة"),
    "NabdhForwardCaptionCopy": ("The photo will be sent as a copy with your caption.", "ستُرسل نسخة من الصورة مع تعليقك."),
    "NabdhForwardSchedule": ("Schedule forward", "جدولة إعادة التوجيه"),
    "NabdhForwardUnavailable": ("This forwarding option is unavailable for the current selection.",
                                "خيار إعادة التوجيه هذا غير متاح للتحديد الحالي."),
}
for index, locale in enumerate(("values", "values-ar")):
    text = "\n".join(f'    <string name="{name}">{escape(values[index])}</string>'
                     for name, values in strings.items())
    (root / "res" / locale / "nabdh_roadmap_batch_one.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + text + '\n</resources>\n')
print("PASS: first v1.5 batch overlays installed")
