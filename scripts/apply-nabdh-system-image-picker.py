#!/usr/bin/env python3
"""Route supported single-image flows through Android's pickers."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-system-image-picker.py TELEGRAM_SOURCE")

repo = Path(__file__).resolve().parents[1]
ui = Path(sys.argv[1]) / "TMessagesProj/src/main/java/org/telegram/ui"
target = ui / "Components/NabdhImagePicker.java"
if target.exists():
    raise SystemExit("Unexpected existing NabdhImagePicker")
target.write_bytes((repo / "overlay/java/NabdhImagePicker.java").read_bytes())
media_import = ui / "Components/NabdhScopedChatMedia.java"
if media_import.exists():
    raise SystemExit("Unexpected existing NabdhScopedChatMedia")
media_import.write_bytes((repo / "overlay/java/NabdhScopedChatMedia.java").read_bytes())


def insert_after(source, anchor, extra):
    if source.count(anchor) != 1:
        raise SystemExit("Pinned image picker anchor changed: " + anchor.strip())
    return source.replace(anchor, anchor + extra, 1)


def replace_once(source, old, new):
    if source.count(old) != 1:
        raise SystemExit("Pinned image picker anchor changed: " + old.strip())
    return source.replace(old, new, 1)


wallpaper = ui / "Components/WallpaperUpdater.java"
source = wallpaper.read_text(encoding="utf-8")
source = insert_after(source, "    public void openGallery() {\n", """        Activity pickerActivity = parentFragment == null ? parentActivity : parentFragment.getParentActivity();
        if (NabdhImagePicker.open(pickerActivity, 11)) {
            return;
        }
""")
old = """                    Bitmap bitmap = ImageLoader.loadBitmap(null, data.getData(), screenSize.x, screenSize.y, true);
                    FileOutputStream stream = new FileOutputStream(currentWallpaperPath);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 87, stream);
                    delegate.didSelectWallpaper(currentWallpaperPath, bitmap, false);"""
new = """                    Bitmap bitmap = ImageLoader.loadBitmap(null, data.getData(), screenSize.x, screenSize.y, true);
                    if (bitmap == null) {
                        return;
                    }
                    try (FileOutputStream stream = new FileOutputStream(currentWallpaperPath)) {
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 87, stream)) {
                            return;
                        }
                    }
                    delegate.didSelectWallpaper(currentWallpaperPath, bitmap, false);"""
if source.count(old) != 1:
    raise SystemExit("Pinned wallpaper URI callback changed")
wallpaper.write_text(source.replace(old, new, 1), encoding="utf-8")

camera = ui / "CameraScanActivity.java"
source = camera.read_text(encoding="utf-8")
source = insert_after(source, "                    final Activity activity = getParentActivity();\n",
                      """                    if (org.telegram.ui.Components.NabdhImagePicker.open(activity, 11)) {
                        return;
                    }
""")
if "requestCode == 11 && data != null && data.getData() != null" not in source:
    raise SystemExit("Pinned camera QR URI callback changed")
camera.write_text(source, encoding="utf-8")

inline_qr = ui / "QrShare/QrScanOverlay.java"
source = inline_qr.read_text(encoding="utf-8")
source = replace_once(source, """            if (!checkGalleryPermission(fragment.getParentActivity())) {
                return;
            }
            // the scanner shrinks back and the picker opens; a picked code goes the same way as a scanned one
            overlay.close();
            pickFromGallery(fragment, accept, onScanned);""",
"""            pickFromGallery(fragment, accept, onScanned, overlay::close);""")
source = insert_after(source,
    "    public static void pickFromGallery(BaseFragment fragment, Utilities.CallbackReturn<String, Boolean> accept, Utilities.Callback<String> onScanned) {\n",
"""        pickFromGallery(fragment, accept, onScanned, () -> {});
    }

    public static void pickFromGallery(BaseFragment fragment, Utilities.CallbackReturn<String, Boolean> accept,
                                       Utilities.Callback<String> onScanned, Runnable onPickerOpened) {
        if (org.telegram.ui.Components.NabdhImagePicker.openForResult(fragment.getParentActivity(), uri -> {
            if (uri != null && !fragment.isFinished) {
                readGalleryQr(fragment, null, uri, accept, onScanned);
            }
        })) {
            onPickerOpened.run();
            return;
        }
        if (!checkGalleryPermission(fragment.getParentActivity())) {
            return;
        }
        onPickerOpened.run();
""")
old_start = "                Utilities.globalQueue.postRunnable(() -> {\n"
old_end = "                });\n            }\n"
start = source.index(old_start, source.index("public static void pickFromGallery"))
end = source.index(old_end, start) + len("                });")
decoder = source[start:end]
decoder = replace_once(decoder, "ImageLoader.loadBitmap(path, null,", "ImageLoader.loadBitmap(path, uri,")
decoder = replace_once(decoder, """                            text = readQr(bitmap, accept);
                            bitmap.recycle();""",
"""                            try {
                                text = readQr(bitmap, accept);
                            } finally {
                                bitmap.recycle();
                            }""")
source = source[:start] + "                readGalleryQr(fragment, path, null, accept, onScanned);" + source[end:]
source = insert_after(source, "        fragment.presentFragment(picker);\n    }\n", """
    private static void readGalleryQr(BaseFragment fragment, String path, android.net.Uri uri,
                                      Utilities.CallbackReturn<String, Boolean> accept,
                                      Utilities.Callback<String> onScanned) {
""" + "\n".join(line[8:] for line in decoder.splitlines()) + "\n    }\n")
inline_qr.write_text(source, encoding="utf-8")

qr_share = ui / "QrShare/QrShareActivity.java"
source = replace_once(qr_share.read_text(encoding="utf-8"), """            if (!QrScanOverlay.checkGalleryPermission(getParentActivity())) {
                return;
            }
            overlay.close();
            QrScanOverlay.pickFromGallery(this, QrScanOverlay::isTelegramLink, link -> {
                if (getParentActivity() != null) {
                    Browser.openUrl(getParentActivity(), link);
                }
            });""", """            QrScanOverlay.pickFromGallery(this, QrScanOverlay::isTelegramLink, link -> {
                if (getParentActivity() != null) {
                    Browser.openUrl(getParentActivity(), link);
                }
            }, overlay::close);""")
qr_share.write_text(source, encoding="utf-8")

dialogs = ui / "DialogsActivity.java"
source = replace_once(dialogs.read_text(encoding="utf-8"), """        if (Build.VERSION.SDK_INT >= 33) {
            if (activity.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.READ_MEDIA_IMAGES);
            }
            if (activity.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.READ_MEDIA_VIDEO);
            }
            if (activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissons.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        } else if ((Build.VERSION.SDK_INT <= 28 || BuildVars.NO_SCOPED_STORAGE) && activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {""",
"""        // On Android 13+ native gallery features request access when the user opens them.
        if (Build.VERSION.SDK_INT < 33 && (Build.VERSION.SDK_INT <= 28 || BuildVars.NO_SCOPED_STORAGE)
                && activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {""")
dialogs.write_text(source, encoding="utf-8")
# Photo-only avatar selection can reuse ImageUpdater's existing URI crop route.
# Keep the combined attachment/video chooser and its native editor.
avatar = ui / "Components/ImageUpdater.java"
source = avatar.read_text(encoding="utf-8")
anchor = "    public void openGallery() {\n        if (parentFragment == null) {\n            return;\n        }\n        final Activity activity = parentFragment.getParentActivity();\n"
source = insert_after(source, anchor, """        if (!canSelectVideo && NabdhImagePicker.open(activity, 14)) {
            return;
        }
        if (canSelectVideo && NabdhImagePicker.openFragmentMedia(
                parentFragment, NabdhImagePicker.AVATAR_MEDIA_REQUEST, true, true, 1)) {
            return;
        }
""")
if "startCrop(null, data.getData());" not in source:
    raise SystemExit("Pinned avatar URI crop callback changed")
source = insert_after(source, """    public void clear() {
""", """        if (nabdhAvatarImport != null) {
            nabdhAvatarImport.cancel();
            nabdhAvatarImport = null;
        }
""")
source = insert_after(source, """    public void onActivityResult(int requestCode, int resultCode, Intent data) {
""", """        if (requestCode == NabdhImagePicker.AVATAR_MEDIA_REQUEST) {
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                importNabdhAvatar(data.getData());
            }
            return;
        }
""")
source = insert_after(source,
"""    public void openPhotoForEdit(String path, String thumb, Pair<Integer, Integer> orientation, boolean isVideo) {
""", """        openPhotoForEdit(path, thumb, orientation, isVideo, null);
    }

    private android.os.CancellationSignal nabdhAvatarImport;

    private void importNabdhAvatar(Uri uri) {
        if (parentFragment == null || parentFragment.isFinished) return;
        if (nabdhAvatarImport != null) nabdhAvatarImport.cancel();
        android.os.CancellationSignal request = new android.os.CancellationSignal();
        nabdhAvatarImport = request;
        BaseFragment owner = parentFragment;
        long userId = UserConfig.getInstance(currentAccount).getClientUserId();
        NabdhScopedChatMedia.load(uri, FileLoader.DEFAULT_MAX_FILE_SIZE, true, canSelectVideo, request, entry -> {
            if (nabdhAvatarImport != request) {
                NabdhScopedChatMedia.discard(entry);
                return;
            }
            nabdhAvatarImport = null;
            if (parentFragment != owner || owner.isFinished || owner.getParentActivity() == null
                    || UserConfig.getInstance(currentAccount).getClientUserId() != userId) {
                NabdhScopedChatMedia.discard(entry);
                return;
            }
            if (entry == null) {
                android.widget.Toast.makeText(owner.getParentActivity(),
                        LocaleController.getString(R.string.UnsupportedAttachment), android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            openPhotoForEdit(entry.path, null, new Pair<>(entry.orientation, entry.invert), entry.isVideo, entry);
        });
    }

    private void openPhotoForEdit(String path, String thumb, Pair<Integer, Integer> orientation,
                                  boolean isVideo, MediaController.PhotoEntry staged) {
        final int pickerAccount = currentAccount;
        final long pickerUserId = UserConfig.getInstance(pickerAccount).getClientUserId();
""")
source = replace_once(source, """        PhotoViewer.getInstance().openPhotoForSelect(arrayList, 0, PhotoViewer.SELECT_TYPE_AVATAR, false, new PhotoViewer.EmptyPhotoViewerProvider() {
""", """        boolean opened = PhotoViewer.getInstance().openPhotoForSelect(arrayList, 0, PhotoViewer.SELECT_TYPE_AVATAR, false, new PhotoViewer.EmptyPhotoViewerProvider() {
            private boolean submitted;

            @Override
            public void onClose() {
                if (!submitted) NabdhScopedChatMedia.discard(staged);
            }

""")
source = replace_once(source,
"""        MediaController.PhotoEntry photoEntry = new MediaController.PhotoEntry(0, 0, 0, path, orientation.first, false, 0, 0, 0).setOrientation(orientation);
""",
"""        MediaController.PhotoEntry photoEntry = staged != null ? staged
                : new MediaController.PhotoEntry(0, 0, 0, path, orientation.first, false, 0, 0, 0).setOrientation(orientation);
""")
source = insert_after(source, """                MediaController.PhotoEntry photoEntry = (MediaController.PhotoEntry) arrayList.get(0);
""", """                if (staged != null && (currentAccount != pickerAccount
                        || UserConfig.getInstance(pickerAccount).getClientUserId() != pickerUserId)) return;
                submitted = true;
""")
source = replace_once(source, """        }, null);
        PhotoViewer.getInstance().closePhotoAfterSelectWithAnimation = true;
""", """        }, null);
        if (!opened) NabdhScopedChatMedia.discard(staged);
        PhotoViewer.getInstance().closePhotoAfterSelectWithAnimation = true;
""")
avatar.write_text(source, encoding="utf-8")

attachment = ui / "Components/ChatAttachAlertPhotoLayout.java"
source = replace_once(attachment.read_text(encoding="utf-8"), """                } else {
                    Intent photoPickerIntent = new Intent(Intent.ACTION_PICK);
                    photoPickerIntent.setType("image/*");
                    if (parentAlert.avatarPicker != 0) {
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, 14);
                    } else {
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, 1);
                    }
                }
                parentAlert.dismiss(true);""",
"""                } else {
                    int requestCode = parentAlert.avatarPicker != 0 ? 14 : 1;
                    if (!NabdhImagePicker.open(parentAlert.baseFragment, requestCode)) {
                        Intent photoPickerIntent = new Intent(Intent.ACTION_PICK);
                        photoPickerIntent.setType("image/*");
                        parentAlert.baseFragment.startActivityForResult(photoPickerIntent, requestCode);
                    }
                }
                parentAlert.dismiss(true);""")
source = insert_after(source, """        } else if (id == open_in) {
""", """            if (usesNabdhScopedGallery()) {
                openNabdhScopedGallery();
                return;
            }
""")
source = replace_once(source, """    private void requestGalleryPermission() {""",
"""    private boolean usesNabdhScopedGallery() {
        return parentAlert.avatarPicker == 2 || parentAlert.baseFragment instanceof ChatActivity
                && ((ChatActivity) parentAlert.baseFragment).canUseNabdhScopedGallery()
                && !parentAlert.isPhotoPicker && !parentAlert.isPollAttach
                && !parentAlert.storyMediaPicker && !parentAlert.restrictEphemeralMessageTypes
                && parentAlert.avatarPicker == 0 && (photoEnabled || videoEnabled);
    }

    private void openNabdhScopedGallery() {
        if (parentAlert.avatarPicker == 2) {
            if (NabdhImagePicker.openFragmentMedia(parentAlert.baseFragment,
                    NabdhImagePicker.AVATAR_MEDIA_REQUEST, true, true, 1)) {
                parentAlert.dismiss(true);
            }
            return;
        }
        ChatActivity chat = (ChatActivity) parentAlert.baseFragment;
        if (NabdhImagePicker.openChatMedia(chat, photoEnabled, videoEnabled, chat.nabdhPickerLimit())) {
            parentAlert.dismiss(true);
        } else {
            ((ChatActivity) parentAlert.baseFragment).showNabdhAttachmentError();
        }
    }

    private void requestGalleryPermission() {
        if (usesNabdhScopedGallery()) {
            openNabdhScopedGallery();
            return;
        }""")
source = replace_once(source, """                } else if (noGalleryPermissions) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        try {
                            fragment.getParentActivity().requestPermissions(new String[]{Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES}, BasePermissionsActivity.REQUEST_CODE_EXTERNAL_STORAGE);
                        } catch (Exception ignore) {}
                    } else {
                        try {
                            fragment.getParentActivity().requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, BasePermissionsActivity.REQUEST_CODE_EXTERNAL_STORAGE);
                        } catch (Exception ignore) {}
                    }
                    return;
                }""",
"""                } else if (noGalleryPermissions) {
                    requestGalleryPermission();
                    return;
                }""")
source = insert_after(source, """                    cell.setUseAnEmojiVisible(showAvatarConstructor);
""", """                    cell.setScopedMediaAction(usesNabdhScopedGallery());
""")
attachment.write_text(source, encoding="utf-8")

gallery = ui / "Components/GalleryEmptyView.java"
source = insert_after(gallery.read_text(encoding="utf-8"),
"""    public void doOnGalleryAccessClick(Runnable listener) {
        galleryAccessButton.setOnClickListener(v -> listener.run());
    }
""", """
    public void setScopedMediaAction(boolean scoped) {
        titleTextView.setText(getString(scoped ? R.string.Gallery
                : R.string.GalleryAccessAllowAccess));
        subtitleTextView.setVisibility(scoped ? GONE : VISIBLE);
        galleryAccessButton.setText(getString(scoped ? R.string.ChooseFromGallery2
                : R.string.GalleryAccessAllowAccessButton), false);
    }
""")
gallery.write_text(source, encoding="utf-8")

chat = ui / "ChatActivity.java"
source = replace_once(chat.read_text(encoding="utf-8"), """                Uri uri = data.getData();
                if (uri.toString().contains("video")) {""",
"""                Uri uri = data.getData();
                String mimeType = null;
                try {
                    mimeType = ApplicationLoader.applicationContext.getContentResolver().getType(uri);
                } catch (RuntimeException error) {
                    FileLog.e(error);
                }
                boolean isVideo = mimeType == null || mimeType.equals("application/octet-stream")
                        ? uri.toString().contains("video") : mimeType.startsWith("video/");
                if (isVideo) {""")
source = insert_after(source, """    private String startVideoEdit;
""", """    private android.os.CancellationSignal nabdhMediaImport;
    private ArrayList<Uri> nabdhPendingMediaSelection;
    private boolean nabdhScopedPreviewOpen;
""")
source = insert_after(source, """    public void onFragmentDestroy() {
""", """        if (nabdhMediaImport != null) {
            nabdhMediaImport.cancel();
            nabdhMediaImport = null;
        }
        nabdhPendingMediaSelection = null;
""")
source = replace_once(source, """                    () -> { if (fragmentView != null) fragmentView.setVisibility(View.VISIBLE); },
""", """                    () -> {
                        if (fragmentView != null) fragmentView.setVisibility(View.VISIBLE);
                        receiveNabdhScopedMedia();
                    },
""")
source = insert_after(source, """    public void onPause() {
""", """        if (nabdhScopedPreviewOpen && hasNabdhMediaPreviewProtection()) {
            PhotoViewer.getInstance().closePhoto(false, false);
        }
""")
source = insert_after(source, """    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
""", """        if (requestCode == NabdhImagePicker.CHAT_MEDIA_REQUEST) {
            if (resultCode == Activity.RESULT_OK) {
                nabdhPendingMediaSelection = NabdhImagePicker.selectedUris(data, nabdhPickerLimit());
                if (nabdhPendingMediaSelection == null) showAttachmentError();
                receiveNabdhScopedMedia();
            }
            return;
        }
""")
source = insert_after(source, """    private void showAttachmentError() {
        if (getParentActivity() == null) {
            return;
        }
        BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.UnsupportedAttachment), themeDelegate).show();
    }
""", """
    public void showNabdhAttachmentError() {
        showAttachmentError();
    }

    public boolean canUseNabdhScopedGallery() {
        return (chatMode == MODE_DEFAULT || chatMode == MODE_SCHEDULED) && !isReport()
                && (chatAttachAlert == null || !chatAttachAlert.restrictEphemeralMessageTypes);
    }

    public int nabdhPickerLimit() {
        return editingMessageObject != null || messageSuggestionParams != null
                || currentChat != null && currentChat.slowmode_enabled && !ChatObject.hasAdminRights(currentChat) ? 1 : 10;
    }

    private boolean isNabdhMediaUnlocked() {
        return !hasNabdhMediaPreviewProtection() || NabdhChatLock.isUnlocked(currentAccount, dialog_id);
    }

    public boolean hasNabdhMediaPreviewProtection() {
        return NabdhChatLock.isLocked(ApplicationLoader.applicationContext, currentAccount, dialog_id);
    }

    private void receiveNabdhScopedMedia() {
        if (nabdhPendingMediaSelection == null || !isNabdhMediaUnlocked()) return;
        ArrayList<Uri> uris = nabdhPendingMediaSelection;
        nabdhPendingMediaSelection = null;
        if (!uris.isEmpty()) importNabdhScopedMedia(uris);
    }

    private void importNabdhScopedMedia(ArrayList<Uri> uris) {
        if (!canUseNabdhScopedGallery() || isFinished || !getUserConfig().isClientActivated()) {
            return;
        }
        if (nabdhMediaImport != null) {
            nabdhMediaImport.cancel();
        }
        final android.os.CancellationSignal request = new android.os.CancellationSignal();
        nabdhMediaImport = request;
        final long userId = getUserConfig().getClientUserId();
        final MessageObject editing = editingMessageObject;
        long limit = getUserConfig().isPremium()
                ? FileLoader.DEFAULT_MAX_FILE_SIZE_PREMIUM : FileLoader.DEFAULT_MAX_FILE_SIZE;
        NabdhScopedChatMedia.loadBatch(uris, limit, ChatObject.canSendPhoto(currentChat), ChatObject.canSendVideo(currentChat),
                request, entries -> {
                    if (nabdhMediaImport != request) {
                        NabdhScopedChatMedia.discardAll(entries);
                        return;
                    }
                    nabdhMediaImport = null;
                    if (isFinished || getParentActivity() == null || getParentLayout() == null
                            || getParentLayout().getLastFragment() != this
                            || getUserConfig().getClientUserId() != userId || !canUseNabdhScopedGallery()
                            || editingMessageObject != editing || !isNabdhMediaUnlocked()) {
                        NabdhScopedChatMedia.discardAll(entries);
                    } else if (entries == null) {
                        showAttachmentError();
                    } else {
                        previewNabdhScopedMedia(entries, userId);
                    }
                });
    }

    private void previewNabdhScopedMedia(ArrayList<MediaController.PhotoEntry> entries, long userId) {
        ArrayList<Object> media = new ArrayList<>(entries);
        PhotoViewer viewer = PhotoViewer.getInstance();
        viewer.setParentActivity(this, themeDelegate);
        viewer.setMaxSelectedPhotos(entries.size(), entries.size() > 1);
        boolean opened = viewer.openPhotoForSelect(media, 0, 0, false, new PhotoViewer.EmptyPhotoViewerProvider() {
            private final java.util.LinkedHashMap<Object, Object> selection = new java.util.LinkedHashMap<>();
            private final ArrayList<MediaController.PhotoEntry> submitted = new ArrayList<>();
            {
                for (MediaController.PhotoEntry entry : entries) selection.put(entry.imageId, entry);
            }

            @Override
            public boolean isPhotoChecked(int index) {
                return selection.containsKey(entries.get(index).imageId);
            }

            @Override
            public int setPhotoChecked(int index, VideoEditedInfo edit) {
                MediaController.PhotoEntry entry = entries.get(index);
                entry.editedInfo = edit;
                if (selection.containsKey(entry.imageId)) return setPhotoUnchecked(entry);
                selection.put(entry.imageId, entry);
                return selection.size() - 1;
            }

            @Override
            public int setPhotoUnchecked(Object object) {
                if (!(object instanceof MediaController.PhotoEntry)) return -1;
                int id = ((MediaController.PhotoEntry) object).imageId;
                int index = getSelectedPhotosOrder().indexOf(id);
                selection.remove(id);
                return index;
            }

            @Override
            public int getSelectedCount() {
                return selection.size();
            }

            @Override
            public ArrayList<Object> getSelectedPhotosOrder() {
                return new ArrayList<>(selection.keySet());
            }

            @Override
            public int getPhotoIndex(int index) {
                return getSelectedPhotosOrder().indexOf(entries.get(index).imageId);
            }

            @Override
            public HashMap<Object, Object> getSelectedPhotos() {
                return selection;
            }

            @Override
            public void sendButtonPressed(int index, VideoEditedInfo edit, boolean notify, int date, int repeat, boolean forceDocument) {
                MediaController.PhotoEntry current = entries.get(index);
                current.editedInfo = edit;
                ArrayList<MediaController.PhotoEntry> chosen = new ArrayList<>();
                for (Object entry : selection.values()) chosen.add((MediaController.PhotoEntry) entry);
                if (chosen.isEmpty()) chosen.add(current);
                if (!canSendNabdhScopedMedia(chosen, userId, forceDocument)) {
                    showAttachmentError();
                    return;
                }
                submitted.addAll(chosen);
                if (chosen.size() == 1) {
                    MediaController.PhotoEntry entry = chosen.get(0);
                    sendMedia(entry, entry.editedInfo, notify, date, repeat, forceDocument, 0);
                } else {
                    sendNabdhScopedAlbum(chosen, userId, notify, date, repeat, forceDocument);
                }
            }

            @Override
            public void onClose() {
                nabdhScopedPreviewOpen = false;
                for (MediaController.PhotoEntry entry : entries) {
                    if (!submitted.contains(entry)) NabdhScopedChatMedia.discard(entry);
                }
            }

            @Override
            public boolean canScrollAway() {
                return false;
            }

            @Override
            public boolean canCaptureMorePhotos() {
                return false;
            }
        }, this);
        nabdhScopedPreviewOpen = opened;
        if (!opened) {
            NabdhScopedChatMedia.discardAll(entries);
            showAttachmentError();
        }
    }

    private boolean canSendNabdhScopedMedia(ArrayList<MediaController.PhotoEntry> chosen, long userId, boolean forceDocument) {
        if (isFinished || getUserConfig().getClientUserId() != userId || !canUseNabdhScopedGallery()
                || !isNabdhMediaUnlocked() || chosen.size() > nabdhPickerLimit()
                || forceDocument && !ChatObject.canSendDocument(currentChat)) return false;
        for (MediaController.PhotoEntry entry : chosen) {
            if (entry.isVideo ? !ChatObject.canSendVideo(currentChat) : !ChatObject.canSendPhoto(currentChat)) return false;
        }
        return true;
    }

    private void sendNabdhScopedAlbum(ArrayList<MediaController.PhotoEntry> chosen, long userId,
                                      boolean notify, int date, int repeat, boolean forceDocument) {
        ArrayList<SendMessagesHelper.SendingMediaInfo> media = new ArrayList<>(chosen.size());
        for (MediaController.PhotoEntry entry : chosen) {
            SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
            info.path = entry.imagePath == null ? entry.path : entry.imagePath;
            info.thumbPath = entry.thumbPath;
            info.coverPath = entry.coverPath;
            info.coverPhoto = entry.coverPhoto;
            info.isVideo = entry.isVideo;
            info.caption = entry.caption == null ? null : entry.caption.toString();
            info.imagePath = entry.imagePath;
            info.highQuality = entry.isHighQuality();
            info.entities = entry.entities;
            info.ttl = entry.ttl;
            info.masks = entry.stickers;
            info.videoEditedInfo = entry.editedInfo;
            info.hasMediaSpoilers = entry.hasSpoiler;
            info.originalPhotoEntry = entry;
            media.add(info);
        }
        AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, media.size(), stars -> {
            if (!canSendNabdhScopedMedia(chosen, userId, forceDocument)) {
                NabdhScopedChatMedia.discardAll(chosen);
                return;
            }
            fillEditingMediaWithCaption(media.get(0).caption, media.get(0).entities);
            SendMessagesHelper.prepareSendingMedia(getAccountInstance(), media, dialog_id, replyingMessageObject,
                    getThreadMessage(), null, replyingQuote, forceDocument, true, editingMessageObject, notify, date,
                    repeat, chatMode, false, null, getMessageChatSendParams(), 0, false, stars,
                    getSendMonoForumPeerId(), getSendMessageSuggestionParams());
            afterMessageSend();
            if (date != 0) {
                scheduledMessagesCount = Math.max(0, scheduledMessagesCount) + media.size();
                updateScheduledInterface(true);
            }
        }, 0);
    }
""")
chat.write_text(source, encoding="utf-8")

viewer = ui / "PhotoViewer.java"
source = replace_once(viewer.read_text(encoding="utf-8"),
"""            if (chatActivity != null && chatActivity.getCurrentEncryptedChat() != null ||
""",
"""            if (chatActivity != null && (chatActivity.getCurrentEncryptedChat() != null
                    || chatActivity.hasNabdhMediaPreviewProtection()) ||
""")
viewer.write_text(source, encoding="utf-8")

story = ui / "Stories/recorder/StoryRecorder.java"
source = insert_after(story.read_text(encoding="utf-8"), """import org.telegram.messenger.UserConfig;
""", """import org.telegram.ui.Components.NabdhImagePicker;
import org.telegram.ui.Components.NabdhScopedChatMedia;
""")
source = replace_once(source, """            if (currentPage == PAGE_CAMERA && !takingPhoto && !takingVideo && requestGalleryPermission()) {
                animateGalleryListView(true);
            }""",
"""            if (currentPage == PAGE_CAMERA && !takingPhoto && !takingVideo
                    && !openNabdhStoryPicker(false) && requestGalleryPermission()) {
                animateGalleryListView(true);
            }""")
source = replace_once(source, """            protected void onGalleryClick() {
                captionEdit.keyboardNotifier.ignore(true);
""", """            protected void onGalleryClick() {
                if (openNabdhStoryPicker(true)) return;
                captionEdit.keyboardNotifier.ignore(true);
""")
source = replace_once(source, """    public void close(boolean animated) {
        if (!isShown) {
            return;
        }
""", """    public void close(boolean animated) {
        if (nabdhStoryImport != null) {
            nabdhStoryImport.cancel();
            nabdhStoryImport = null;
        }
        if (!isShown) {
            return;
        }
""")
source = replace_once(source, """    private boolean requestGalleryPermission() {
        if (activity != null) {
            boolean noGalleryPermission = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                noGalleryPermission = (
                    activity.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED ||
                    activity.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED
                );
                if (noGalleryPermission) {
                    activity.requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO}, 114);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                noGalleryPermission = activity.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED;
                if (noGalleryPermission) {
                    activity.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 114);
                }
            }
            return !noGalleryPermission;
        }
        return true;
    }
""", """    private boolean requestGalleryPermission() {
        if (activity == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return activity.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    && activity.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED;
        }
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || activity.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private android.os.CancellationSignal nabdhStoryImport;

    private boolean openNabdhStoryPicker(boolean insertPhoto) {
        final long userId = UserConfig.getInstance(currentAccount).getClientUserId();
        final StoryEntry editing = outputEntry;
        if (nabdhStoryImport != null) nabdhStoryImport.cancel();
        final android.os.CancellationSignal request = new android.os.CancellationSignal();
        nabdhStoryImport = request;
        boolean opened = NabdhImagePicker.openMediaForResult(activity, true, !insertPhoto, uri -> {
            if (nabdhStoryImport != request) return;
            if (uri == null || !isShown) {
                nabdhStoryImport = null;
                return;
            }
            long limit = UserConfig.getInstance(currentAccount).isPremium()
                    ? FileLoader.DEFAULT_MAX_FILE_SIZE_PREMIUM : FileLoader.DEFAULT_MAX_FILE_SIZE;
            NabdhScopedChatMedia.load(uri, limit, true, !insertPhoto, request, photo -> {
                if (nabdhStoryImport != request) {
                    NabdhScopedChatMedia.discard(photo);
                    return;
                }
                nabdhStoryImport = null;
                if (!isShown || UserConfig.selectedAccount != currentAccount
                        || UserConfig.getInstance(currentAccount).getClientUserId() != userId
                        || (insertPhoto ? editing == null || outputEntry != editing : currentPage != PAGE_CAMERA)) {
                    NabdhScopedChatMedia.discard(photo);
                } else if (photo == null) {
                    downloadButton.showToast(R.raw.error, getString(R.string.UnsupportedAttachment));
                } else if (insertPhoto) {
                    createPhotoPaintView();
                    outputEntry.editedMedia = true;
                    paintView.appearAnimation(paintView.createPhoto(photo.path, false));
                } else {
                    openNabdhStoryMedia(photo);
                }
            });
        });
        if (!opened) nabdhStoryImport = null;
        return opened;
    }

    private void openNabdhStoryMedia(MediaController.PhotoEntry photo) {
        StoryEntry story = StoryEntry.fromPhotoEntry(photo);
        story.fileDeletable = true;
        story.thumbPath = null;
        story.botId = botId;
        story.botLang = botLang;
        fromGallery = true;
        mode = photo.isVideo ? MODE_VIDEO : MODE_PHOTO;
        showVideoTimer(false, true);
        modeSwitcherView.switchMode(mode);
        recordControl.startAsVideo(mode == MODE_VIDEO);
        if (collageLayoutView.hasLayout()) {
            outputFile = null;
            story.videoVolume = 1.0f;
            if (collageLayoutView.push(story)) {
                outputEntry = StoryEntry.asCollage(collageLayoutView.getLayout(), collageLayoutView.getContent());
            }
            updateActionBarButtons(true);
        } else {
            story.setupMultipleStoriesSelector();
            outputEntry = story;
            StoryPrivacySelector.applySaved(currentAccount, outputEntry);
            navigateTo(PAGE_PREVIEW, true);
        }
    }
""")
story.write_text(source, encoding="utf-8")

print("PASS: scoped wallpaper, QR, profile media, stories and chat attachments")
