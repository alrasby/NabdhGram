package net.nabdhserv.cardtest;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebView;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Runs in the debug application's process and renders its actual DialogCell. */
public final class DialogCellProbe extends Instrumentation {
    private static final String PERSISTED_THEME = "NabdhGram • Soft Mint";
    private static final String PERSISTED_NIGHT_THEME = "NabdhGram • Dark Glass";
    private static final int PERSISTED_STYLE = 0;
    private String phase;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        phase = arguments == null ? null : arguments.getString("phase");
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        Throwable[] failure = new Throwable[1];
        runOnMainSync(() -> {
            try {
                if ("save-theme".equals(phase) || "verify-theme".equals(phase)) {
                    exerciseThemeRestart();
                } else {
                    exerciseCell();
                    exerciseCenteredTitle();
                    exerciseProxySurface();
                    exerciseApkAttachment();
                    exerciseProductivityLocale();
                    exerciseSmartViewHost();
                    exerciseDetachedSettingsCallbacks();
                    exerciseTranslationSurface();
                    exerciseTransferSpeedCard();
                    exerciseCastAccess();
                }
            } catch (Throwable error) {
                failure[0] = error;
            }
        });
        if (failure[0] == null && phase == null) {
            try {
                exerciseBrowser();
                exerciseCamera();
            } catch (Throwable error) {
                failure[0] = error;
            }
        }
        if (failure[0] == null) {
            String success = phase == null
                    ? "DIALOG_CELL_PASS: 500 gesture cycles, 500 render cycles, tray dispatch, native local action transitions, localized productivity tools, all six settings destinations and card insets, settings search with Quiet Stories, Download Center back action, Smart View navigation host, detached theme/settings callbacks, encrypted Workspace, full centered title with status badge, proxy surface, APK installer intent, Translator settings and provider tap, native translation bar and photo/video captions, transfer card controls and upload windows, Alyamama font and ML Kit inventory, offline WebView and Camera2 capture"
                    : "THEME_RESTART_PASS: " + phase;
            result.putString("stream", "\n" + success + "\n");
            finish(Activity.RESULT_OK, result);
        } else {
            result.putString("stream", "\nDIALOG_CELL_FAIL: " + Log.getStackTraceString(failure[0]));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void exerciseTransferSpeedCard() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        Class<?> screenType = loader.loadClass("org.telegram.ui.NabdhGramFeatureCategoryActivity");
        Class<?> toolbarType = loader.loadClass("org.telegram.ui.ActionBar.ActionBar");
        Class<?> preferencesType = loader.loadClass("org.telegram.messenger.NabdhTransferSpeed");
        Class<?> controller = loader.loadClass("org.telegram.messenger.MessagesController");
        android.content.SharedPreferences prefs = (android.content.SharedPreferences)
                controller.getMethod("getMainSettings", int.class).invoke(null, 0);
        String downloadKey = (String) preferencesType.getField("DOWNLOAD_MODE").get(null);
        String uploadKey = (String) preferencesType.getField("UPLOAD_BOOST").get(null);
        boolean hadDownload = prefs.contains(downloadKey);
        boolean hadUpload = prefs.contains(uploadKey);
        int previousMode = prefs.getInt(downloadKey, 0);
        boolean previousUpload = prefs.getBoolean(uploadKey, false);
        try {
            prefs.edit().putInt(downloadKey, 0).putBoolean(uploadKey, false).commit();
            int title = loader.loadClass("org.telegram.messenger.R$string").getField("NabdhNetworkTitle").getInt(null);
            Object screen = screenType.getConstructor(int.class, int.class, int.class).newInstance(title, 0, 501);
            Class<?> base = screenType.getSuperclass();
            base.getMethod("setCurrentAccount", int.class).invoke(screen, 0);
            Field toolbar = base.getDeclaredField("actionBar");
            toolbar.setAccessible(true);
            toolbar.set(screen, toolbarType.getConstructor(Context.class).newInstance(app));
            ViewGroup root = (ViewGroup) screenType.getMethod("createView", Context.class).invoke(screen, app);
            int width = Math.round(360 * app.getResources().getDisplayMetrics().density);
            int height = Math.round(700 * app.getResources().getDisplayMetrics().density);
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);

            Class<?> slider = loader.loadClass("org.telegram.ui.Components.SlideChooseView");
            Class<?> decoration = loader.loadClass("org.telegram.ui.Components.NabdhGlassRowDecoration");
            ViewGroup content = (ViewGroup) root.getChildAt(0);
            for (int i = 0; i < content.getChildCount(); i++) {
                View row = content.getChildAt(i);
                if (!(row instanceof LinearLayout) || ((LinearLayout) row).getChildCount() != 3) continue;
                LinearLayout card = (LinearLayout) row;
                View modeControl = card.getChildAt(1);
                if (!slider.isInstance(modeControl)) continue;
                if (!Boolean.TRUE.equals(decoration.getMethod("isGlassCard", View.class).invoke(null, card))) {
                    throw new AssertionError("Transfer controls lost their themed card");
                }
                Method selected = slider.getMethod("getSelectedIndex");
                for (int mode : new int[]{1, 2, 0}) {
                    float x = mode == 0 ? 1 : mode == 2 ? modeControl.getWidth() - 1 : modeControl.getWidth() / 2f;
                    long time = SystemClock.uptimeMillis();
                    for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                        MotionEvent tap = MotionEvent.obtain(time, time, action, x, modeControl.getHeight() / 2f, 0);
                        modeControl.dispatchTouchEvent(tap);
                        tap.recycle();
                    }
                    if (prefs.getInt(downloadKey, -1) != mode || !Integer.valueOf(mode).equals(selected.invoke(modeControl))) {
                        throw new AssertionError("Slider did not save download mode " + mode);
                    }
                }

                Class<?> operationType = loader.loadClass("org.telegram.messenger.FileUploadOperation");
                Object operation = operationType.getConstructor(int.class, String.class, boolean.class, long.class, int.class)
                        .newInstance(0, "upload-probe", false, 0L, 0);
                for (String field : new String[]{"isBigFile", "uploadChunkSize", "maxRequestsCount"}) {
                    Field value = operationType.getDeclaredField(field);
                    value.setAccessible(true);
                    if ("isBigFile".equals(field)) value.setBoolean(operation, true);
                    else value.setInt(operation, "uploadChunkSize".equals(field) ? 512 * 1024 : 16);
                }
                Method window = operationType.getDeclaredMethod("requestWindow");
                window.setAccessible(true);
                if (!Integer.valueOf(16).equals(window.invoke(operation))) {
                    throw new AssertionError("Unexpected baseline upload window");
                }
                View upload = card.getChildAt(2);
                upload.performClick();
                if (!prefs.getBoolean(uploadKey, false) || !Integer.valueOf(32).equals(window.invoke(operation))) {
                    throw new AssertionError("Upload switch did not expand the in-flight request window");
                }
                Field slow = operationType.getDeclaredField("slowNetwork");
                slow.setAccessible(true);
                slow.setBoolean(operation, true);
                int onSlow = (Integer) window.invoke(operation);
                upload.performClick();
                if (prefs.getBoolean(uploadKey, true) || onSlow >= 16 || !Integer.valueOf(onSlow).equals(window.invoke(operation))) {
                    throw new AssertionError("Upload boost changed the slow-network window");
                }
                return;
            }
            throw new AssertionError("Download settings page is missing the transfer card");
        } finally {
            android.content.SharedPreferences.Editor restore = prefs.edit();
            if (hadDownload) restore.putInt(downloadKey, previousMode); else restore.remove(downloadKey);
            if (hadUpload) restore.putBoolean(uploadKey, previousUpload); else restore.remove(uploadKey);
            restore.commit();
        }
    }

    private void exerciseSmartViewHost() throws Exception {
        Context context = getTargetContext();
        ClassLoader loader = context.getClassLoader();
        Class<?> dialogsType = loader.loadClass("org.telegram.ui.DialogsActivity");
        Class<?> tabsType = loader.loadClass("org.telegram.ui.MainTabsActivity");
        Class<?> pagerHost = loader.loadClass("org.telegram.ui.ViewPagerActivity");
        Class<?> pagerType = loader.loadClass("org.telegram.ui.ViewPagerActivity$ViewPagerActivityPagerLayout");
        Class<?> layout = loader.loadClass("org.telegram.ui.ActionBar.INavigationLayout");
        Class<?> base = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
        Object tabs = tabsType.getConstructor().newInstance();
        Object dialogs = dialogsType.getConstructor(Bundle.class).newInstance(new Bundle());
        Object pager = pagerType.getConstructor(pagerHost, Context.class).newInstance(tabs, context);
        Field tabsPager = pagerHost.getDeclaredField("viewPager");
        tabsPager.setAccessible(true);
        tabsPager.set(tabs, pager);
        Field chats = tabsType.getDeclaredField("dialogsActivity");
        chats.setAccessible(true);
        chats.set(tabs, dialogs);
        Field parent = base.getDeclaredField("parentLayout");
        parent.setAccessible(true);
        Object[] top = {tabs};
        parent.set(dialogs, Proxy.newProxyInstance(loader, new Class<?>[]{layout}, (proxy, method, args) ->
                "getLastFragment".equals(method.getName()) ? top[0] : null));
        Method expectedTab = tabsType.getDeclaredMethod("positionChats");
        expectedTab.setAccessible(true);
        int chatTab = (int) expectedTab.invoke(tabs);
        Field position = pagerType.getField("currentPosition");
        Method allows = dialogsType.getMethod("nabdhIsSmartViewHost");
        position.setInt(pager, chatTab);
        if (!Boolean.TRUE.equals(allows.invoke(dialogs))) {
            throw new AssertionError("Smart View rejected the active Chats tab");
        }
        position.setInt(pager, (chatTab + 1) % 2);
        if (!Boolean.FALSE.equals(allows.invoke(dialogs))) {
            throw new AssertionError("Smart View allowed an inactive Chats tab");
        }
        top[0] = dialogs;
        if (!Boolean.TRUE.equals(allows.invoke(dialogs))) {
            throw new AssertionError("Smart View rejected a standalone dialogs list");
        }
    }

    private void exerciseDownloadBackControl(Context context, ClassLoader loader, boolean rtl) throws Exception {
        Class<?> fieldType = loader.loadClass("org.telegram.ui.Components.FragmentSearchField");
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        Object searchField = fieldType.getConstructor(Context.class, theme).newInstance(context, null);
        boolean[] returned = {false};
        fieldType.getMethod("setNabdhBackAction", Runnable.class).invoke(searchField, (Runnable) () -> returned[0] = true);
        Field searchIcon = fieldType.getDeclaredField("searchIcon");
        searchIcon.setAccessible(true);
        View back = (View) searchIcon.get(searchField);
        if (back.getVisibility() != View.VISIBLE || back.getScaleX() != (rtl ? -1f : 1f)
                || !back.performClick() || !returned[0]) {
            throw new AssertionError("Download Center back action is missing or points the wrong way");
        }
    }

    private void exerciseDetachedSettingsCallbacks() throws Exception {
        ClassLoader loader = getTargetContext().getClassLoader();
        Class<?> settingsType = loader.loadClass("org.telegram.ui.SettingsActivity");
        Object settings = settingsType.getConstructor().newInstance();
        Method header = settingsType.getDeclaredMethod("setActionBarVisibilityFactor", float.class);
        header.setAccessible(true);
        Method update = settingsType.getDeclaredMethod("updateActionBarVisible", boolean.class, boolean.class);
        update.setAccessible(true);
        header.invoke(settings, 0.5f);
        update.invoke(settings, false, true);

        Class<?> tabsType = loader.loadClass("org.telegram.ui.MainTabsActivity");
        Class<?> pagerType = loader.loadClass("org.telegram.ui.ViewPagerActivity");
        Method clearHidden = pagerType.getDeclaredMethod("clearAllHiddenFragments");
        clearHidden.setAccessible(true);
        clearHidden.invoke(tabsType.getConstructor().newInstance());
    }

    private void exerciseTranslationSurface() throws Exception {
        Context context = getTargetContext();
        ClassLoader loader = context.getClassLoader();
        Class<?> buttonType = loader.loadClass("org.telegram.ui.Components.TranslateButton");
        View bar = (View) buttonType.getConstructor(Context.class, int.class, long.class,
                loader.loadClass("org.telegram.ui.ActionBar.BaseFragment"),
                loader.loadClass("org.telegram.ui.ActionBar.Theme$ResourcesProvider"))
                .newInstance(context, 0, -123L, null, null);
        Method setLabel = buttonType.getDeclaredMethod("setNabdhReadingLabel", CharSequence.class);
        setLabel.setAccessible(true);
        String originalAction = "Show Original (Russian)";
        setLabel.invoke(bar, originalAction);
        ViewGroup row = (ViewGroup) bar;
        View labelView = row.getChildAt(0);
        CharSequence label = (CharSequence) labelView.getClass().getMethod("getText").invoke(labelView);
        if (!(label instanceof Spanned) || !label.toString().endsWith(originalAction)
                || ((Spanned) label).getSpans(0, label.length(), ImageSpan.class).length != 1
                || !(row.getChildAt(1) instanceof ImageView) || !row.getChildAt(1).isClickable()) {
            throw new AssertionError("Native translation bar lost its icon, text or options");
        }
        int width = View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY);
        int height = View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY);
        bar.measure(width, height);
        bar.layout(0, 0, bar.getMeasuredWidth(), bar.getMeasuredHeight());
        if (row.getChildAt(1).getRight() <= labelView.getRight()) {
            throw new AssertionError("Translation options must sit on the trailing edge");
        }

        Class<?> model = loader.loadClass("org.telegram.messenger.MessageObject");
        android.graphics.Typeface alyamama = android.graphics.Typeface.createFromAsset(context.getAssets(), "fonts/Alyamama.ttf");
        android.graphics.Paint arabicText = new android.graphics.Paint();
        arabicText.setTypeface(alyamama);
        if (!arabicText.hasGlyph("ي")) throw new AssertionError("Alyamama Arabic glyph could not render");

        Class<?> importer = loader.loadClass("org.telegram.messenger.NabdhImportedFont");
        Method copyFont = importer.getDeclaredMethod("copyFont", java.io.DataInputStream.class,
                java.io.DataOutputStream.class);
        copyFont.setAccessible(true);
        File imported = File.createTempFile("font-probe", ".ttf", context.getCacheDir());
        try {
            try (java.io.DataInputStream input = new java.io.DataInputStream(
                        context.getAssets().open("fonts/Alyamama.ttf"));
                 java.io.DataOutputStream output = new java.io.DataOutputStream(new java.io.FileOutputStream(imported))) {
                copyFont.invoke(null, input, output);
            }
            if (new android.graphics.Typeface.Builder(imported).build() == null) {
                throw new AssertionError("A valid local font was rejected");
            }
            try (java.io.DataInputStream input = new java.io.DataInputStream(
                        new java.io.ByteArrayInputStream(new byte[]{0, 0, 0, 0}));
                 java.io.DataOutputStream output = new java.io.DataOutputStream(new java.io.ByteArrayOutputStream())) {
                copyFont.invoke(null, input, output);
                throw new AssertionError("A non-font document was accepted");
            } catch (java.lang.reflect.InvocationTargetException expected) {
                if (!(expected.getCause() instanceof java.io.IOException)) throw expected;
            }
        } finally {
            imported.delete();
        }

        android.content.SharedPreferences appearance = context.getSharedPreferences(
                "nabdhgram_appearance", Context.MODE_PRIVATE);
        String previousFont = appearance.getString("font_family", null);
        try {
            appearance.edit().putString("font_family", "alyamama").commit();
            Class<?> utility = loader.loadClass("org.telegram.messenger.AndroidUtilities");
            Object face = utility.getMethod("getTypeface", String.class).invoke(null, "fonts/rregular.ttf");
            Class<?> settingsRow = loader.loadClass("org.telegram.ui.SettingsActivity$SettingCell");
            Class<?> themeProvider = loader.loadClass("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Object cell = settingsRow.getConstructor(Context.class, themeProvider).newInstance(context, null);
            settingsRow.getMethod("set", int.class, int.class, int.class,
                    CharSequence.class, CharSequence.class, CharSequence.class)
                    .invoke(cell, 0, 0, 0, "إعدادات نبض جرام", "اللغة", "العربية");
            for (String field : new String[]{"titleView", "subtitleView", "valueView"}) {
                java.lang.reflect.Field labelField = settingsRow.getDeclaredField(field);
                labelField.setAccessible(true);
                if (!face.equals(((TextView) labelField.get(cell)).getTypeface())) {
                    throw new AssertionError("Native settings ignored Alyamama in " + field);
                }
            }
        } finally {
            appearance.edit().putString("font_family", previousFont).commit();
        }
        status("Alyamama native settings labels and local font validation passed");

        Class<?> packs = loader.loadClass("org.telegram.ui.Components.NabdhTranslationPacksActivity");
        Method hasPack = packs.getMethod("hasInstalledModel", java.util.Set.class, String.class);
        Class<?> modelBuilder = loader.loadClass("com.google.mlkit.nl.translate.TranslateRemoteModel$Builder");
        Object arBuilder = modelBuilder.getConstructor(String.class).newInstance("ar");
        Object arModel = modelBuilder.getMethod("build").invoke(arBuilder);
        if (!Boolean.TRUE.equals(hasPack.invoke(null, java.util.Collections.emptySet(), "en"))
                || Boolean.TRUE.equals(hasPack.invoke(null, java.util.Collections.emptySet(), "ar"))
                || !Boolean.TRUE.equals(hasPack.invoke(null, java.util.Collections.singleton(arModel), "ar"))) {
            throw new AssertionError("Offline model readiness differs from the SDK inventory");
        }
        Class<?> reader = loader.loadClass("org.telegram.ui.NabdhChatReadingTranslation");
        Method deviceLanguage = reader.getDeclaredMethod("deviceModelLanguage", String.class);
        deviceLanguage.setAccessible(true);
        for (String[] pair : new String[][]{{"ar", "ar-OM"}, {"ru", "RU-ru"}, {"uk", "uk_UA"}, {"be", "be-BY"}}) {
            if (!pair[0].equals(deviceLanguage.invoke(null, pair[1]))) {
                throw new AssertionError("ML Kit did not resolve the model for " + pair[1]);
            }
        }
        if (deviceLanguage.invoke(null, "am") != null) {
            throw new AssertionError("ML Kit incorrectly offers an Amharic translation model");
        }
        Method localTranslate = reader.getDeclaredMethod("translateDevice", String.class, String.class,
                String.class, java.util.Set.class, java.util.function.BooleanSupplier.class,
                java.util.function.BiConsumer.class);
        localTranslate.setAccessible(true);
        for (String source : new String[]{"ru", "uk", "be"}) {
            Integer[] result = {null};
            localTranslate.invoke(null, "Hello", source, "en", java.util.Collections.singleton(source),
                    (java.util.function.BooleanSupplier) () -> true,
                    (java.util.function.BiConsumer<String, Integer>) (translated, reason) -> result[0] = reason);
            if (!Integer.valueOf(0).equals(result[0])) {
                throw new AssertionError("Manual source did not bypass language detection or honor exclusions: " + source);
            }
        }
        status("ML Kit Cyrillic model tags and explicit source selection passed");
        Method sameLanguage = reader.getDeclaredMethod("sameLanguage", String.class, String.class);
        sameLanguage.setAccessible(true);
        for (String invalid : new String[]{null, "_", "-", "", "und", "auto"}) {
            if (Boolean.TRUE.equals(sameLanguage.invoke(null, invalid, "en"))
                    || Boolean.TRUE.equals(sameLanguage.invoke(null, "en", invalid))) {
                throw new AssertionError("Invalid saved translation language was accepted");
            }
        }
        if (!Boolean.TRUE.equals(sameLanguage.invoke(null, "pt_BR", "pt-PT"))) {
            throw new AssertionError("Regional language matching changed");
        }
        Class<?> settings = loader.loadClass("org.telegram.ui.NabdhTranslationSettingsActivity");
        Method storedLanguage = settings.getDeclaredMethod("storedLanguage", android.content.SharedPreferences.class, String.class);
        storedLanguage.setAccessible(true);
        android.content.SharedPreferences saved = context.getSharedPreferences("nabdh_translation_regression_probe", Context.MODE_PRIVATE);
        try {
            saved.edit().putInt("target", 3).commit();
            if (storedLanguage.invoke(null, saved, "target") != null) {
                throw new AssertionError("Non-string translation language was accepted");
            }
            saved.edit().putString("target", "_").commit();
            if (storedLanguage.invoke(null, saved, "target") != null) {
                throw new AssertionError("Malformed translation language was accepted");
            }
            saved.edit().putString("target", "zh-Hant-TW").commit();
            if (!"zh-Hant-TW".equals(storedLanguage.invoke(null, saved, "target"))) {
                throw new AssertionError("Valid language script and region were lost");
            }
        } finally {
            saved.edit().clear().commit();
        }
        Method eligibleType = reader.getDeclaredMethod("isTextOrCaptionType", int.class);
        eligibleType.setAccessible(true);
        for (String kind : new String[]{"TYPE_TEXT", "TYPE_FILE", "TYPE_GIF", "TYPE_VOICE"}) {
            if (!Boolean.TRUE.equals(eligibleType.invoke(null, model.getField(kind).getInt(null)))) {
                throw new AssertionError("Translation rejected a supported text or caption type: " + kind);
            }
        }
        if (Boolean.TRUE.equals(eligibleType.invoke(null, model.getField("TYPE_PAID_MEDIA").getInt(null)))) {
            throw new AssertionError("Translation accepted paid media");
        }
        Class<?> messageType = loader.loadClass("org.telegram.tgnet.TLRPC$Message");
        Class<?> translationType = loader.loadClass("org.telegram.tgnet.TLRPC$TL_textWithEntities");
        Method setTranslation = model.getMethod("nabdhSetReadingTranslation", translationType, boolean.class);
        for (String kind : new String[]{"TYPE_TEXT", "TYPE_PHOTO", "TYPE_VIDEO"}) {
            boolean video = "TYPE_VIDEO".equals(kind);
            boolean isCaption = video || "TYPE_PHOTO".equals(kind);
            Object message = newTl(loader, "TL_message");
            Object peer = loader.loadClass("org.telegram.tlgen.TLGen_Peer_peerChannel").getConstructor().newInstance();
            peer.getClass().getField("channel_id").setLong(peer, 123L);
            messageType.getField("peer_id").set(message, peer);
            messageType.getField("id").setInt(message, 42);
            String original = "Исходный текст";
            messageType.getField("message").set(message, original);
            Object media = newTl(loader, video ? "TL_messageMediaDocument" : "TL_messageMediaPhoto");
            if (video) {
                Object document = newTl(loader, "TL_document");
                document.getClass().getField("mime_type").set(document, "video/mp4");
                @SuppressWarnings("unchecked")
                java.util.List<Object> attributes = (java.util.List<Object>) document.getClass().getField("attributes").get(document);
                attributes.add(newTl(loader, "TL_documentAttributeVideo"));
                media.getClass().getField("document").set(media, document);
            } else if (isCaption) {
                media.getClass().getField("photo").set(media, newTl(loader, "TL_photo"));
            }
            if (isCaption) messageType.getField("media").set(message, media);
            Object object = model.getConstructor(int.class, messageType, boolean.class, boolean.class)
                    .newInstance(0, message, false, false);
            int type = model.getField(kind).getInt(null);
            if (model.getField("type").getInt(object) != type) {
                throw new AssertionError("Unexpected type for channel media fixture: " + type);
            }
            Field caption = model.getField(isCaption ? "caption" : "messageText");
            Object translation = newTl(loader, "TL_textWithEntities");
            translationType.getField("text").set(translation, "Translated caption");
            setTranslation.invoke(object, translation, false);
            if (!"Translated caption".contentEquals((CharSequence) caption.get(object))) {
                throw new AssertionError("Translated channel caption missing for type " + type);
            }
            setTranslation.invoke(object, translation, true);
            if (!(original + "\n\nTranslated caption").contentEquals((CharSequence) caption.get(object))) {
                throw new AssertionError("Bilingual channel caption missing for type " + type);
            }
            setTranslation.invoke(object, null, false);
            if (!original.contentEquals((CharSequence) caption.get(object))
                    || !original.equals(messageType.getField("message").get(message))) {
                throw new AssertionError("Channel caption did not restore the unchanged original");
            }
        }
        Log.i("NabdhTranslationProbe", "TRANSLATION_SURFACE_PASS: native bar and photo/video captions");
    }

    private static Object newTl(ClassLoader loader, String name) throws Exception {
        return loader.loadClass("org.telegram.tgnet.TLRPC$" + name).getConstructor().newInstance();
    }

    private void exerciseCastAccess() throws Exception {
        ClassLoader loader = getTargetContext().getClassLoader();
        Class<?> service = loader.loadClass("org.telegram.messenger.chromecast.ChromecastFileServer");
        Class<?> session = loader.loadClass("fi.iki.elonen.NanoHTTPD$IHTTPSession");
        Class<?> method = loader.loadClass("fi.iki.elonen.NanoHTTPD$Method");
        Object server = service.getConstructor().newInstance();
        Method serve = service.getMethod("serve", session);
        String url = (String) service.getMethod("getUrlToSource", String.class, String.class)
                .invoke(null, "localhost", "/assets/default");
        String[] paths = {"/", "/assets/default", Uri.parse(url).getPath()};
        for (int i = 0; i < paths.length; i++) {
            String path = paths[i];
            Object verb = method.getField(i == 2 ? "OPTIONS" : "GET").get(null);
            Object request = Proxy.newProxyInstance(loader, new Class<?>[]{session}, (proxy, call, args) -> {
                if (call.getName().equals("getUri")) return path;
                if (call.getName().equals("getMethod")) return verb;
                throw new AssertionError("Unexpected Cast request accessor " + call.getName());
            });
            try (java.io.Closeable response = (java.io.Closeable) serve.invoke(server, request)) {
                Object status = response.getClass().getMethod("getStatus").invoke(response);
                int expected = i == 2 ? 200 : 404;
                if (!status.equals(status.getClass().getField(expected == 200 ? "OK" : "NOT_FOUND").get(null))) {
                    throw new AssertionError("Cast route authorization returned " + status + " instead of " + expected);
                }
            }
        }
    }

    private void exerciseProductivityLocale() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        Class<?> controllerType = loader.loadClass("org.telegram.messenger.LocaleController");
        Object controller = controllerType.getMethod("getInstance").invoke(null);
        Field locale = controllerType.getDeclaredField("currentLocale");
        locale.setAccessible(true);
        Field rtl = controllerType.getField("isRTL");
        Object previousLocale = locale.get(controller);
        boolean previousRtl = rtl.getBoolean(null);
        Class<?> resources = loader.loadClass("org.telegram.messenger.R$string");
        int title = resources.getField("NabdhV1UnreadDigestTitle").getInt(null);
        int close = resources.getField("NabdhV1Close").getInt(null);
        int row = resources.getField("NabdhV1UnreadDigestRow").getInt(null);
        Class<?> strings = loader.loadClass("org.telegram.ui.NabdhStrings");
        Method get = strings.getMethod("get", Context.class, int.class);
        Method format = strings.getMethod("format", Context.class, int.class, Object[].class);
        try {
            for (String language : new String[]{"en", "ar"}) {
                boolean arabic = language.equals("ar");
                locale.set(controller, java.util.Locale.forLanguageTag(language));
                rtl.setBoolean(null, arabic);
                String heading = (String) get.invoke(null, app, title);
                String button = (String) get.invoke(null, app, close);
                String entry = (String) format.invoke(null, app, row, new Object[]{"Fixture chat", 2});
                if (!heading.contains(arabic ? "ملخص" : "digest") ||
                        !button.equals(arabic ? "إغلاق" : "Close") ||
                        !entry.contains("Fixture chat") || !entry.contains(arabic ? "غير مقروءة" : "Unread")) {
                    throw new AssertionError("Productivity labels did not use the selected app language: " + language);
                }
                int nativeFailure = resources.getField("TranslationFailedAlert2").getInt(null);
                String failure = (String) get.invoke(null, app, nativeFailure);
                if (failure.trim().isEmpty() || failure.startsWith("LOC_ERR")) {
                    throw new AssertionError("Telegram's translation error is unavailable in " + language);
                }
                exerciseSettingsNavigation(app, loader);
                exerciseDownloadBackControl(app, loader, arabic);
                exerciseSettingsCardInsets(app, loader, arabic);
                exerciseTranslatorSettings(app, loader, arabic);
            }
        } finally {
            locale.set(controller, previousLocale);
            rtl.setBoolean(null, previousRtl);
        }
    }

    private void exerciseSettingsNavigation(Context context, ClassLoader loader) throws Exception {
        Class<?> base = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
        Class<?> layout = loader.loadClass("org.telegram.ui.ActionBar.INavigationLayout");
        Class<?> toolbarType = loader.loadClass("org.telegram.ui.ActionBar.ActionBar");
        Class<?> hub = loader.loadClass("org.telegram.ui.NabdhGramSettingsActivity");
        Class<?> category = loader.loadClass("org.telegram.ui.NabdhGramFeatureCategoryActivity");
        Class<?> translator = loader.loadClass("org.telegram.ui.NabdhTranslationSettingsActivity");
        Class<?> resources = loader.loadClass("org.telegram.messenger.R$string");
        Method text = loader.loadClass("org.telegram.ui.NabdhStrings").getMethod("get", Context.class, int.class);
        Field toolbar = base.getDeclaredField("actionBar");
        toolbar.setAccessible(true);
        Field parent = base.getDeclaredField("parentLayout");
        parent.setAccessible(true);
        Object[] opened = new Object[1];
        Object navigation = Proxy.newProxyInstance(loader, new Class<?>[]{layout}, (proxy, method, args) -> {
            if ("presentFragment".equals(method.getName())) {
                opened[0] = args[0];
                return true;
            }
            return null;
        });
        Object settings = hub.getConstructor().newInstance();
        toolbar.set(settings, toolbarType.getConstructor(Context.class).newInstance(context));
        parent.set(settings, navigation);
        View home = (View) hub.getMethod("createView", Context.class).invoke(settings, context);
        Object menu = toolbarType.getField("menu").get(toolbar.get(settings));
        Object search = menu.getClass().getMethod("getItem", int.class).invoke(menu, 0);
        android.widget.EditText query = (android.widget.EditText) search.getClass()
                .getMethod("getSearchField").invoke(search);
        int translationLabel = resources.getField("NabdhHTranslation").getInt(null);
        for (String setting : new String[]{"NabdhTranslatorManagePacks", "NabdhYandexTranslator"}) {
            int label = resources.getField(setting).getInt(null);
            query.setText((String) text.invoke(null, context, label));
            View match = findSettingsOption(home, (String) text.invoke(null, context, translationLabel));
            if (match == null || !match.performClick() || !translator.isInstance(opened[0])) {
                throw new AssertionError("Settings search did not open the Translator for " + setting);
            }
        }
        query.setText("");
        int stealthId = resources.getField("NabdhVisibilityStealth").getInt(null);
        String stealth = (String) text.invoke(null, context, stealthId);
        if (findSettingsOption(home, stealth) == null) {
            throw new AssertionError("Story Stealth Mode missing from the settings home");
        }
        int quietId = resources.getField("NabdhQuietStories").getInt(null);
        String quiet = (String) text.invoke(null, context, quietId);
        if (findSettingsOption(home, quiet) == null) {
            throw new AssertionError("Quiet Stories missing from the settings home");
        }
        query.setText(quiet);
        if (findSettingsOption(home, quiet) == null || findSettingsOption(home, stealth) != null) {
            throw new AssertionError("Quiet Stories and Story Stealth must have distinct search results");
        }
        query.setText("");
        String[] sections = {"NabdhAppearanceTitle", "NabdhLanguageTitle", "NabdhPrivacyTitle", "NabdhNetworkTitle",
                "NabdhShieldTitle", "NabdhProductivityTitle"};
        View appearance = findSettingsOption(home, (String) text.invoke(null, context,
                resources.getField("NabdhAppearanceTitle").getInt(null)));
        View language = findSettingsOption(home, (String) text.invoke(null, context,
                resources.getField("NabdhLanguageTitle").getInt(null)));
        if (!followsSetting(appearance, language)) {
            throw new AssertionError("Language must be the next card below Appearance");
        }
        int deferredTitle = resources.getField("NabdhIntelligenceTitle").getInt(null);
        if (findSettingsOption(home, (String) text.invoke(null, context, deferredTitle)) != null) {
            throw new AssertionError("Deferred intelligence section appeared in public settings");
        }
        float density = context.getResources().getDisplayMetrics().density;
        int width = View.MeasureSpec.makeMeasureSpec(Math.round(320 * density), View.MeasureSpec.EXACTLY);
        int height = View.MeasureSpec.makeMeasureSpec(Math.round(640 * density), View.MeasureSpec.EXACTLY);
        for (String section : sections) {
            int titleId = resources.getField(section).getInt(null);
            View entry = findSettingsOption(home, (String) text.invoke(null, context, titleId));
            opened[0] = null;
            if (entry == null || !entry.performClick() || !category.isInstance(opened[0])) {
                throw new AssertionError("Cannot open settings section " + section);
            }
            Object destination = opened[0];
            toolbar.set(destination, toolbarType.getConstructor(Context.class).newInstance(context));
            View page = (View) category.getMethod("createView", Context.class).invoke(destination, context);
            page.measure(width, height);
            page.layout(0, 0, page.getMeasuredWidth(), page.getMeasuredHeight());
            if ("NabdhPrivacyTitle".equals(section)) {
                View scheduled = findSettingsOption(page, (String) text.invoke(null, context,
                        resources.getField("NabdhHScheduled").getInt(null)));
                View locks = findSettingsOption(page, (String) text.invoke(null, context,
                        resources.getField("NabdhChatLockTitle").getInt(null)));
                if (!followsSetting(scheduled, locks)) {
                    throw new AssertionError("Chat locks must be the next card below Scheduled messages");
                }
                for (String duplicate : new String[]{"NabdhPrivacyNotifications", "NabdhPrivacySessions", "NabdhVisibilityStealth"}) {
                    int id = resources.getField(duplicate).getInt(null);
                    if (findSettingsOption(page, (String) text.invoke(null, context, id)) != null) {
                        throw new AssertionError("Native setting duplicated in NabdhGram settings: " + duplicate);
                    }
                }
            }
            if ("NabdhNetworkTitle".equals(section)) {
                parent.set(destination, navigation);
                String[] order = {"NabdhHData", "NabdhMapPreviewsTitle", "NabdhMediaGuardian", "NabdhHProxy"};
                ViewGroup networkRows = (ViewGroup) ((ViewGroup) page).getChildAt(0);
                int previous = -1;
                for (String key : order) {
                    String label = (String) text.invoke(null, context, resources.getField(key).getInt(null));
                    View option = findSettingsOption(networkRows, label);
                    if (option == null) throw new AssertionError("Missing network setting " + key);
                    View directChild = option;
                    while (directChild.getParent() instanceof View && directChild.getParent() != networkRows) {
                        directChild = (View) directChild.getParent();
                    }
                    int index = networkRows.indexOfChild(directChild);
                    // Settings rows may share a group. Their laid-out Y coordinates preserve visual order.
                    int y = index * 10000 + option.getTop();
                    if (y <= previous) throw new AssertionError("Incorrect network settings order: " + key);
                    previous = y;
                }
                View proxyRow = findSettingsOption(page, (String) text.invoke(null, context,
                        resources.getField("NabdhHProxy").getInt(null)));
                opened[0] = null;
                proxyRow.performClick();
                if (!category.isInstance(opened[0])) throw new AssertionError("Proxy banner destination missing");
                toolbar.set(opened[0], toolbarType.getConstructor(Context.class).newInstance(context));
                View proxy = (View) category.getMethod("createView", Context.class).invoke(opened[0], context);
                for (String sibling : new String[]{"NabdhMapPreviewsTitle", "NabdhMediaGuardian"}) {
                    if (findSettingsOption(proxy, (String) text.invoke(null, context, resources.getField(sibling).getInt(null))) != null) {
                        throw new AssertionError("Duplicated media setting under Proxy banner: " + sibling);
                    }
                }
            }
            if ("NabdhAppearanceTitle".equals(section)) {
                String caption = (String) text.invoke(null, context, translationLabel);
                if (findSettingsOption(page, caption) != null) {
                    throw new AssertionError("Translator appeared in Appearance");
                }
            }
            if ("NabdhLanguageTitle".equals(section)) {
                parent.set(destination, navigation);
                int translationTitle = resources.getField("NabdhHTranslation").getInt(null);
                View translation = findSettingsOption(page, (String) text.invoke(null, context, translationTitle));
                opened[0] = null;
                if (translation == null || !translation.performClick() || !translator.isInstance(opened[0])) {
                    throw new AssertionError("Translation settings did not open the Translator directly");
                }
            }
        }
    }

    private static boolean followsSetting(View first, View second) {
        if (first == null || second == null || !(first.getParent() instanceof ViewGroup)
                || first.getParent() != second.getParent()) return false;
        ViewGroup group = (ViewGroup) first.getParent();
        return group.indexOfChild(second) == group.indexOfChild(first) + 1;
    }

    private static View findSettingsOption(View view, String title) {
        if (view.getVisibility() != View.VISIBLE) return null;
        CharSequence description = view.getContentDescription();
        if (view.isClickable() && description != null
                && (title.contentEquals(description) || description.toString().startsWith(title + ". "))) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup children = (ViewGroup) view;
            for (int i = 0; i < children.getChildCount(); i++) {
                View match = findSettingsOption(children.getChildAt(i), title);
                if (match != null) return match;
            }
        }
        return null;
    }

    private void exerciseTranslatorSettings(Context context, ClassLoader loader, boolean arabic) throws Exception {
        Class<?> screenType = loader.loadClass("org.telegram.ui.NabdhTranslationSettingsActivity");
        Class<?> toolbarType = loader.loadClass("org.telegram.ui.ActionBar.ActionBar");
        Class<?> locale = loader.loadClass("org.telegram.messenger.LocaleController");
        Class<?> strings = loader.loadClass("org.telegram.messenger.R$string");
        Class<?> rowType = loader.loadClass("org.telegram.ui.Cells.TextSettingsCell");
        Object screen = screenType.getConstructor().newInstance();
        Field toolbar = screenType.getSuperclass().getDeclaredField("actionBar");
        toolbar.setAccessible(true);
        Object actionBar = toolbarType.getConstructor(Context.class).newInstance(context);
        toolbar.set(screen, actionBar);
        ViewGroup view = (ViewGroup) screenType.getMethod("createView", Context.class).invoke(screen, context);
        screenType.getMethod("onResume").invoke(screen);
        String title = arabic ? "المترجم" : "Translator";
        if (!title.contentEquals((CharSequence) toolbarType.getMethod("getTitle").invoke(actionBar))) {
            throw new AssertionError("Translator title did not follow the app language");
        }

        for (String nativeSetting : new String[]{"DoNotTranslate", "ShowTranslateButton", "ShowTranslateChatButton"}) {
            int id = strings.getField(nativeSetting).getInt(null);
            String label = (String) locale.getMethod("getString", int.class).invoke(null, id);
            if (hasTextLabel(view, label)) {
                throw new AssertionError("Native language setting was duplicated in Translator: " + nativeSetting);
            }
        }
        ViewGroup rows = (ViewGroup) view.getChildAt(0);
        ViewGroup messages = (ViewGroup) rows.getChildAt(1);
        Class<?> decoration = loader.loadClass("org.telegram.ui.Components.NabdhGlassRowDecoration");
        if (!Boolean.TRUE.equals(decoration.getMethod("isGlassCard", View.class).invoke(null, messages))) {
            throw new AssertionError("Translator settings did not use the shared theme card");
        }
        Method getTextView = rowType.getMethod("getTextView");
        String providerTitle = arabic ? "مزود ترجمة المحادثات" : "Chat translation provider";
        boolean tappedProvider = false;
        for (int i = 0; i < messages.getChildCount(); i++) {
            View row = messages.getChildAt(i);
            if (!rowType.isInstance(row)) continue;
            CharSequence label = ((TextView) getTextView.invoke(row)).getText();
            if (providerTitle.contentEquals(label)) {
                ViewGroup details = (ViewGroup) messages.getChildAt(i + 1);
                if (details.getVisibility() != View.GONE || !row.performClick() || details.getVisibility() != View.VISIBLE) {
                    throw new AssertionError("Translator provider choices did not open");
                }
                View telegram = details.getChildAt(0);
                View onDevice = details.getChildAt(1);
                View initial = onDevice.isSelected() ? onDevice : telegram;
                try {
                    if (!onDevice.performClick() || !onDevice.isSelected() || telegram.isSelected()
                            || !telegram.performClick() || !telegram.isSelected() || onDevice.isSelected()) {
                        throw new AssertionError("Translator provider selection did not update");
                    }
                } finally {
                    initial.performClick();
                }
                if (!row.performClick() || details.getVisibility() != View.GONE) {
                    throw new AssertionError("Translator provider did not open and close its in-page details");
                }
                tappedProvider = true;
            }
        }
        if (!tappedProvider) {
            throw new AssertionError("Translator is missing its conversation provider");
        }
    }

    private static boolean hasTextLabel(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasTextLabel(group.getChildAt(i), label)) return true;
            }
        }
        return false;
    }

    private void exerciseSettingsCardInsets(Context context, ClassLoader loader, boolean rtl) throws Exception {
        Class<?> category = loader.loadClass("org.telegram.ui.NabdhGramFeatureCategoryActivity");
        Class<?> actionBarType = loader.loadClass("org.telegram.ui.ActionBar.ActionBar");
        Class<?> baseFragment = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
        Class<?> decoration = loader.loadClass("org.telegram.ui.Components.NabdhGlassRowDecoration");
        Method isGlass = decoration.getMethod("isGlassCard", View.class);
        Field actionBar = baseFragment.getDeclaredField("actionBar");
        actionBar.setAccessible(true);
        float density = context.getResources().getDisplayMetrics().density;
        int width = View.MeasureSpec.makeMeasureSpec(Math.round(320 * density), View.MeasureSpec.EXACTLY);
        int height = View.MeasureSpec.makeMeasureSpec(Math.round(640 * density), View.MeasureSpec.EXACTLY);
        for (int feature : new int[]{402, 601, 602}) {
            Object detail = category.getConstructor(int.class, int.class, int.class)
                    .newInstance(0, 0, feature);
            actionBar.set(detail, actionBarType.getConstructor(Context.class).newInstance(context));
            ViewGroup screen = (ViewGroup) category.getMethod("createView", Context.class).invoke(detail, context);
            screen.measure(width, height);
            screen.layout(0, 0, screen.getMeasuredWidth(), screen.getMeasuredHeight());
            ViewGroup content = (ViewGroup) screen.getChildAt(0);
            int minimumPad = Math.round(16 * density);
            boolean found = false;
            for (int i = 0; i < content.getChildCount(); i++) {
                View row = content.getChildAt(i);
                if (!(row instanceof LinearLayout) || !Boolean.TRUE.equals(isGlass.invoke(null, row))) continue;
                if (row.getPaddingLeft() >= minimumPad && row.getPaddingRight() >= minimumPad
                        && row.getPaddingTop() >= Math.round(12 * density)
                        && row.getPaddingBottom() >= Math.round(12 * density)) {
                    found = true;
                    break;
                }
            }
            // The app disables Android's automatic RTL in its manifest. Verify the
            // physical card insets under both app languages.
            if (!found) {
                throw new AssertionError("Missing card insets for feature " + feature + ", RTL=" + rtl);
            }
        }
    }

    private static final class ApkSourceActivity extends Activity {
        Intent opened;
        boolean missingPhotoPicker;
        boolean missingDocumentPicker;
        boolean missingContentPicker;

        ApkSourceActivity(Context context) {
            attachBaseContext(context);
        }

        @Override public void startActivityForResult(Intent intent, int requestCode) {
            if ((missingPhotoPicker && android.provider.MediaStore.ACTION_PICK_IMAGES.equals(intent.getAction()))
                    || (missingDocumentPicker && Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction()))
                    || (missingContentPicker && Intent.ACTION_GET_CONTENT.equals(intent.getAction()))) {
                throw new android.content.ActivityNotFoundException();
            }
            if (opened != null) {
                throw new AssertionError("Attachment started more than one activity");
            }
            opened = intent;
        }
    }

    private void exerciseSystemImagePicker() throws Exception {
        Context app = getTargetContext();
        Class<?> picker = app.getClassLoader().loadClass("org.telegram.ui.Components.NabdhImagePicker");
        Method open = picker.getMethod("open", Activity.class, int.class);
        for (boolean missingPhotoPicker : new boolean[]{false, true}) {
            ApkSourceActivity source = new ApkSourceActivity(app);
            source.missingPhotoPicker = missingPhotoPicker;
            if (!(boolean) open.invoke(null, source, 11)) {
                throw new AssertionError("Available Android image picker was not launched");
            }
            boolean useDocuments = android.os.Build.VERSION.SDK_INT < 33 || missingPhotoPicker;
            String action = useDocuments ? Intent.ACTION_OPEN_DOCUMENT : android.provider.MediaStore.ACTION_PICK_IMAGES;
            if (source.opened == null || !action.equals(source.opened.getAction())
                    || !"image/*".equals(source.opened.getType())
                    || (useDocuments && !source.opened.hasCategory(Intent.CATEGORY_OPENABLE))) {
                throw new AssertionError("Image picker did not request a single image from Android");
            }
        }
        Method normalize = picker.getMethod("normalizeDocuments", Intent.class, int.class);
        android.net.Uri first = android.net.Uri.parse("content://fixture/photo.jpg");
        android.content.ClipData selection = android.content.ClipData.newRawUri("files", first);
        for (String name : new String[]{"video.mp4", "paper.pdf", "archive.zip", "audio.ogg", "notes.txt"}) {
            selection.addItem(new android.content.ClipData.Item(android.net.Uri.parse("content://fixture/" + name)));
        }
        Intent pickResult = new Intent().setData(first);
        pickResult.setClipData(selection);
        Intent normalized = (Intent) normalize.invoke(null, pickResult, Integer.MAX_VALUE);
        if (normalized == null || normalized.getData() != null || normalized.getClipData().getItemCount() != 6
                || normalize.invoke(null, pickResult, 1) != null) {
            throw new AssertionError("Mixed documents lost a URI or bypassed a single-item chat restriction");
        }

        ApkSourceActivity legacy = new ApkSourceActivity(app);
        legacy.missingPhotoPicker = true;
        legacy.missingDocumentPicker = true;
        if (!(boolean) open.invoke(null, legacy, 11) || legacy.opened == null
                || !Intent.ACTION_GET_CONTENT.equals(legacy.opened.getAction())
                || !"image/*".equals(legacy.opened.getType())
                || !legacy.opened.hasCategory(Intent.CATEGORY_OPENABLE)) {
            throw new AssertionError("Missing Photo Picker and DocumentsUI must fall back to image-only GET_CONTENT");
        }

        ApkSourceActivity unavailable = new ApkSourceActivity(app);
        unavailable.missingPhotoPicker = true;
        unavailable.missingDocumentPicker = true;
        unavailable.missingContentPicker = true;
        if ((boolean) open.invoke(null, unavailable, 11) || unavailable.opened != null) {
            throw new AssertionError("Missing Android pickers must leave the native fallback available");
        }
    }

    private void exerciseApkAttachment() throws Exception {
        exerciseSystemImagePicker();
        Context app = getTargetContext();
        if (!app.getPackageManager().canRequestPackageInstalls()) {
            throw new AssertionError("Direct APK test requires the Android install-source app-op");
        }
        File cache = new File(app.getFilesDir(), "cache");
        if (!cache.isDirectory() && !cache.mkdirs()) {
            throw new AssertionError("Could not create attachment fixture directory");
        }
        ClassLoader loader = app.getClassLoader();
        Class<?> utilities = loader.loadClass("org.telegram.messenger.AndroidUtilities");
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        Method openForView = utilities.getMethod("openForView", File.class, String.class,
                String.class, Activity.class, theme, boolean.class);
        File attachment = File.createTempFile("installer-attachment-", ".bin", cache);
        try {
            try (FileOutputStream output = new FileOutputStream(attachment)) {
                output.write(0x50);
            }
            ApkSourceActivity source = new ApkSourceActivity(app);
            if (!(boolean) openForView.invoke(null, attachment, "fixture.APK",
                    "application/octet-stream", source, null, false)) {
                throw new AssertionError("Generic-MIME APK was not handled");
            }
            Intent opened = source.opened;
            Uri uri = opened == null ? null : opened.getData();
            if (uri == null || !Intent.ACTION_VIEW.equals(opened.getAction())
                    || !"application/vnd.android.package-archive".equals(opened.getType())
                    || !"content".equals(uri.getScheme())
                    || !(app.getPackageName() + ".provider").equals(uri.getAuthority())
                    || (opened.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0
                    || (opened.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0) {
                throw new AssertionError("Direct APK was not passed to Android as a read-only package archive");
            }
            try (InputStream input = app.getContentResolver().openInputStream(uri)) {
                if (input == null || input.read() != 0x50) {
                    throw new AssertionError("The installer URI does not expose the selected attachment");
                }
            }
            ApkSourceActivity restricted = new ApkSourceActivity(app);
            if (!(boolean) openForView.invoke(null, attachment, "fixture.apk",
                    "application/octet-stream", restricted, null, true) || restricted.opened != null) {
                throw new AssertionError("Restricted attachments must never launch the installer");
            }
        } finally {
            attachment.delete();
        }
    }

    private void exerciseCenteredTitle() throws Exception {
        Context app = getTargetContext();
        Class<?> actionBar = app.getClassLoader().loadClass("org.telegram.ui.ActionBar.ActionBar");
        Class<?> simpleText = app.getClassLoader().loadClass("org.telegram.ui.ActionBar.SimpleTextView");
        Field titles = actionBar.getDeclaredField("titleTextView");
        titles.setAccessible(true);
        float density = app.getResources().getDisplayMetrics().density;
        for (int direction : new int[]{View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
            View bar = (View) actionBar.getConstructor(Context.class).newInstance(app);
            bar.setLayoutDirection(direction);
            actionBar.getMethod("setUseContainerForTitles").invoke(bar);
            actionBar.getMethod("setCenterTitleAndGlass", boolean.class).invoke(bar, true);
            Object menu = actionBar.getMethod("createMenu").invoke(bar);
            Method add = menu.getClass().getMethod("addItemWithWidth", int.class, int.class, int.class);
            for (int i = 1; i <= 3; i++) add.invoke(menu, i, 0, Math.round(48 * density));
            android.graphics.drawable.Drawable status = new android.graphics.drawable.ColorDrawable(0xff007f80) {
                @Override public int getIntrinsicWidth() { return Math.round(26 * density); }
                @Override public int getIntrinsicHeight() { return Math.round(26 * density); }
            };
            actionBar.getMethod("setTitle", CharSequence.class, android.graphics.drawable.Drawable.class)
                    .invoke(bar, "NabdhGram", status);
            int width = Math.round(296 * density);
            bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(Math.round(56 * density), View.MeasureSpec.EXACTLY));
            bar.layout(0, 0, width, bar.getMeasuredHeight());
            View title = (View) ((Object[]) titles.get(bar))[0];
            android.text.Layout layout = (android.text.Layout) simpleText.getMethod("getLayout").invoke(title);
            if (layout == null || !"NabdhGram".contentEquals(layout.getText())
                    || title.getRight() > ((View) menu).getLeft()) {
                throw new AssertionError("Centered title was clipped or overlapped the toolbar, direction=" + direction);
            }
            width = Math.round(480 * density);
            bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(Math.round(56 * density), View.MeasureSpec.EXACTLY));
            bar.layout(0, 0, width, bar.getMeasuredHeight());
            if (Math.abs(title.getLeft() + title.getRight() - width) > 2) {
                throw new AssertionError("Title is not at the screen midpoint when room is available");
            }
        }
        exerciseHomeConnectionTitle();
    }

    private void exerciseHomeConnectionTitle() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        Class<?> dialogs = loader.loadClass("org.telegram.ui.DialogsActivity");
        Class<?> base = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
        Class<?> storiesClass = loader.loadClass("org.telegram.ui.Stories.DialogStoriesCell");
        Class<?> strings = loader.loadClass("org.telegram.messenger.R$string");
        Class<?> locale = loader.loadClass("org.telegram.messenger.LocaleController");
        Object home = dialogs.getConstructor(Bundle.class).newInstance(new Bundle());
        View toolbar = (View) dialogs.getMethod("createActionBar", Context.class).invoke(home, app);
        Field toolbarField = base.getDeclaredField("actionBar");
        toolbarField.setAccessible(true);
        toolbarField.set(home, toolbar);
        Class<?> actionBar = loader.loadClass("org.telegram.ui.ActionBar.ActionBar");
        actionBar.getMethod("setTitle", CharSequence.class).invoke(toolbar, "NabdhGram");
        actionBar.getMethod("setCenterTitleAndGlass", boolean.class).invoke(toolbar, true);
        Object stories = storiesClass.getConstructor(Context.class, base, int.class, int.class)
                .newInstance(app, home, 0, storiesClass.getField("TYPE_DIALOGS").getInt(null));
        dialogs.getField("dialogStoriesCell").set(home, stories);
        Field storiesSubtitle = storiesClass.getDeclaredField("subtitleOverlayContainer");
        storiesSubtitle.setAccessible(true);
        Field storiesTitleOverlay = storiesClass.getDeclaredField("hasOverlayText");
        storiesTitleOverlay.setAccessible(true);
        ViewGroup[] subtitles = {
                (ViewGroup) actionBar.getMethod("getAdditionalSubTitleOverlayContainer").invoke(toolbar),
                (ViewGroup) storiesSubtitle.get(stories),
        };
        Method update = dialogs.getMethod("setTitleOverlayText", String.class, int.class, Runnable.class);
        Method getTitle = actionBar.getMethod("getTitle");
        Method localized = locale.getMethod("getString", String.class, int.class);
        int[] proxyClicks = {0};
        Runnable openProxy = () -> proxyClicks[0]++;
        for (String key : new String[]{"ConnectingToProxyWithDots", "Updating", "WaitingForNetwork", "Connecting"}) {
            int id = strings.getField(key).getInt(null);
            boolean canOpenProxy = key.startsWith("Connecting");
            update.invoke(home, key, id, canOpenProxy ? openProxy : null);
            if (!"NabdhGram".equals(getTitle.invoke(toolbar)) || storiesTitleOverlay.getBoolean(stories)) {
                throw new AssertionError(key + " displaced the home title");
            }
            CharSequence expected = (CharSequence) localized.invoke(null, key, id);
            for (ViewGroup subtitle : subtitles) {
                int childCount = subtitle.getChildCount();
                if (childCount == 0 || !android.text.TextUtils.equals(
                        ((TextView) subtitle.getChildAt(childCount - 1)).getText(), expected)
                        || subtitle.isClickable() != canOpenProxy) {
                    throw new AssertionError(key + " is missing from the home connection subtitle");
                }
                if (canOpenProxy) {
                    subtitle.performClick();
                }
            }
        }
        update.invoke(home, null, 0, null);
        if (proxyClicks[0] != 4 || subtitles[0].isClickable() || subtitles[1].isClickable()
                || !"NabdhGram".equals(getTitle.invoke(toolbar))) {
            throw new AssertionError("Connected home header retained an obsolete proxy action");
        }
    }

    private void exerciseProxySurface() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        Class<?> proxy = loader.loadClass("org.telegram.ui.ProxyListActivity");
        Class<?> cell = loader.loadClass("org.telegram.ui.ProxyListActivity$TextDetailProxyCell");
        Class<?> decoration = loader.loadClass("org.telegram.ui.Components.NabdhGlassRowDecoration");
        Class<?> styles = loader.loadClass("org.telegram.ui.Components.NabdhAppearancePrefs");
        Method setStyle = styles.getMethod("setUiStyle", Context.class, int.class);
        int previous = (int) styles.getMethod("uiStyle").invoke(null);
        View row = (View) cell.getConstructor(proxy, Context.class)
                .newInstance(proxy.getConstructor().newInstance(), app);
        Method style = decoration.getMethod("applyCardStyle", View.class);
        Method isCard = decoration.getMethod("isGlassCard", View.class);
        try {
            setStyle.invoke(null, app, styles.getField("UI_CLASSIC").getInt(null));
            style.invoke(null, row);
            if ((boolean) isCard.invoke(null, row)) {
                throw new AssertionError("Classic proxy row received a Glass card");
            }
            setStyle.invoke(null, app, styles.getField("UI_HYBRID").getInt(null));
            style.invoke(null, row);
            if (!(boolean) isCard.invoke(null, row)) {
                throw new AssertionError("Proxy row did not receive the shared card surface");
            }
        } finally {
            setStyle.invoke(null, app, previous);
        }
    }

    private void exerciseBrowser() throws Exception {
        Context target = getTargetContext();
        Intent launch = new Intent().setClassName(target, "org.telegram.ui.NabdhBrowserActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity browser = startActivitySync(launch);
        try {
            Field webField = browser.getClass().getDeclaredField("web");
            webField.setAccessible(true);
            WebView web = (WebView) webField.get(browser);
            final boolean[] secured = new boolean[1];
            final String title = "Nabdh offline browser check";
            runOnMainSync(() -> {
                android.webkit.WebSettings settings = web.getSettings();
                secured[0] = web.getUrl() == null && !settings.getJavaScriptEnabled()
                        && !settings.getAllowContentAccess() && !settings.getAllowFileAccess()
                        && settings.getMixedContentMode() == android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW;
                web.loadDataWithBaseURL("https://example.test/",
                        "<title>" + title + "</title><script>document.title='unexpected';</script>"
                                + "<p>Offline test page</p>", "text/html", "UTF-8", null);
            });
            if (!secured[0]) throw new AssertionError("Browser unexpectedly navigated or relaxed defaults");
            String[] result = new String[1];
            long deadline = SystemClock.uptimeMillis() + 10000;
            do {
                runOnMainSync(() -> result[0] = web.getTitle());
                if (title.equals(result[0])) return;
                SystemClock.sleep(100);
            } while (SystemClock.uptimeMillis() < deadline);
            throw new AssertionError("Offline WebView did not load with JavaScript off");
        } finally {
            runOnMainSync(browser::finish);
        }
    }

    private void exerciseCamera() throws Exception {
        Context target = getTargetContext();
        Intent launch = new Intent().setClassName(target, "org.telegram.ui.NabdhCameraActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity camera = startActivitySync(launch);
        Field shutterField = camera.getClass().getDeclaredField("shutterButton");
        Field timerField = camera.getClass().getDeclaredField("timerButton");
        Field photoField = camera.getClass().getDeclaredField("lastPhotoFile");
        shutterField.setAccessible(true);
        timerField.setAccessible(true);
        photoField.setAccessible(true);
        View shutter = (View) shutterField.get(camera);
        try {
            boolean[] ready = new boolean[1];
            long deadline = SystemClock.uptimeMillis() + 15000;
            do {
                runOnMainSync(() -> ready[0] = shutter.isEnabled());
                if (ready[0]) break;
                SystemClock.sleep(100);
            } while (SystemClock.uptimeMillis() < deadline);
            if (!ready[0]) throw new AssertionError("Camera2 emulator preview did not become ready");
            TextView timer = (TextView) timerField.get(camera);
            boolean[] timerFits = new boolean[1];
            runOnMainSync(() -> {
                android.text.Layout layout = timer.getLayout();
                timerFits[0] = layout != null && layout.getHeight() <=
                        timer.getHeight() - timer.getCompoundPaddingTop() - timer.getCompoundPaddingBottom();
            });
            if (!timerFits[0]) throw new AssertionError("Camera2 shutter timer label was cropped");
            runOnMainSync(shutter::performClick);
            deadline = SystemClock.uptimeMillis() + 15000;
            do {
                File photo = (File) photoField.get(camera);
                if (photo != null && photo.isFile() && photo.length() > 0) {
                    try (InputStream input = new java.io.FileInputStream(photo)) {
                        if (input.read() == 0xff && input.read() == 0xd8) return;
                    }
                    throw new AssertionError("Camera2 capture was not a JPEG");
                }
                SystemClock.sleep(100);
            } while (SystemClock.uptimeMillis() < deadline);
            throw new AssertionError("Camera2 did not save an emulator capture");
        } finally {
            runOnMainSync(camera::finish);
            File photo = (File) photoField.get(camera);
            if (photo != null) photo.delete();
        }
    }

    private void exerciseThemeRestart() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        loader.loadClass("org.telegram.messenger.ApplicationLoader")
                .getMethod("postInitApplication").invoke(null);
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme");
        Class<?> info = loader.loadClass("org.telegram.ui.ActionBar.Theme$ThemeInfo");
        Class<?> appearance = loader.loadClass("org.telegram.ui.Components.NabdhAppearancePrefs");
        android.content.SharedPreferences prefs = (android.content.SharedPreferences)
                loader.loadClass("org.telegram.messenger.MessagesController")
                        .getMethod("getGlobalMainSettings").invoke(null);
        Object selected = theme.getMethod("getTheme", String.class).invoke(null, PERSISTED_THEME);
        Object night = theme.getMethod("getTheme", String.class).invoke(null, PERSISTED_NIGHT_THEME);
        if (selected == null || night == null) throw new AssertionError("Bundled day or night theme missing");
        if ("save-theme".equals(phase)) {
            theme.getMethod("applyTheme", info, boolean.class, boolean.class)
                    .invoke(null, selected, true, false);
            appearance.getMethod("setUiStyle", Context.class, int.class)
                    .invoke(null, app, PERSISTED_STYLE);
            theme.getMethod("setCurrentNightTheme", info).invoke(null, night);
            theme.getMethod("saveAutoNightThemeConfig").invoke(null);
        }
        Object current = theme.getMethod("getCurrentTheme").invoke(null);
        int style = (Integer) appearance.getMethod("uiStyle").invoke(null);
        String savedTheme = prefs.getString("theme", null);
        String savedNightTheme = prefs.getString("nighttheme", null);
        if (current != selected || style != PERSISTED_STYLE || !PERSISTED_THEME.equals(savedTheme)
                || !PERSISTED_NIGHT_THEME.equals(savedNightTheme)
                || theme.getMethod("getCurrentNightTheme").invoke(null) != night) {
            throw new AssertionError("Appearance mismatch in " + phase
                    + ": active theme=" + info.getMethod("getKey").invoke(current)
                    + ", saved theme=" + savedTheme + ", saved night theme=" + savedNightTheme
                    + ", UI style=" + style);
        }
        if ("save-theme".equals(phase)) {
            // Instrumentation exits without the normal Activity stop lifecycle.
            // Wait for preceding asynchronous writes without supplying replacement values.
            android.content.SharedPreferences stylePrefs =
                    app.getSharedPreferences("nabdh_appearance_packs_v1", Context.MODE_PRIVATE);
            if (!prefs.edit().commit() || !stylePrefs.edit().commit()) {
                throw new AssertionError("Could not flush pending appearance preferences to disk");
            }
        }
    }

    private void exerciseEncryptedWorkspace(Context app, ClassLoader loader) throws Exception {
        Class<?> workspace = loader.loadClass("org.telegram.ui.Components.NabdhWorkspace");
        Class<?> noteType = loader.loadClass("org.telegram.ui.Components.NabdhWorkspace$Note");
        Class<?> fragmentType = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
        Method save = workspace.getDeclaredMethod("save", Context.class, CharSequence.class,
                String.class, int.class, long.class, long.class, int.class, boolean.class);
        Method visible = workspace.getDeclaredMethod("visible", fragmentType, noteType);
        Method update = workspace.getDeclaredMethod("update", Context.class, noteType, boolean.class);
        save.setAccessible(true);
        visible.setAccessible(true);
        update.setAccessible(true);
        Method list = workspace.getMethod("list", Context.class);
        android.content.SharedPreferences prefs =
                app.getSharedPreferences("nabdh_workspace_encrypted_v1", Context.MODE_PRIVATE);
        String previous = prefs.getString("entries", null);
        String task = "CI local task about a sample message";
        String manual = "CI manual note";
        try {
            workspace.getMethod("save", Context.class, CharSequence.class, String.class)
                    .invoke(null, app, manual, "fixture");
            save.invoke(null, app, task, "fixture", 0, 345L, 42L, 73, true);
            String envelope = prefs.getString("entries", "");
            if (!envelope.contains(".") || envelope.contains(task) || envelope.contains(manual)) {
                throw new AssertionError("Workspace does not store an encrypted envelope");
            }
            java.util.List<?> notes = (java.util.List<?>) list.invoke(null, app);
            Object linked = notes.get(0);
            Object unlinked = notes.get(1);
            if (!task.equals(noteType.getField("text").get(linked))
                    || (Boolean) visible.invoke(null, null, linked)
                    || !(Boolean) visible.invoke(null, null, unlinked)) {
                throw new AssertionError("Workspace lost notes or exposed a linked task without its account");
            }
            update.invoke(null, app, linked, false);
            Field done = noteType.getDeclaredField("done");
            done.setAccessible(true);
            if (!done.getBoolean(((java.util.List<?>) list.invoke(null, app)).get(0))) {
                throw new AssertionError("Linked task completion did not persist");
            }
            update.invoke(null, app, linked, true);
            Object remaining = ((java.util.List<?>) list.invoke(null, app)).get(0);
            if (!manual.equals(noteType.getField("text").get(remaining))) {
                throw new AssertionError("Workspace removed the wrong note");
            }
        } finally {
            if (!prefs.edit().putString("entries", previous).commit()) {
                throw new AssertionError("Could not restore test device workspace");
            }
        }
    }

    private void exerciseCell() throws Exception {
        Context app = getTargetContext();
        ClassLoader loader = app.getClassLoader();
        loader.loadClass("org.telegram.messenger.ApplicationLoader")
                .getMethod("postInitApplication").invoke(null);
        exerciseEncryptedWorkspace(app, loader);
        String cellName = "org.telegram.ui.Cells.DialogCell";
        Class<?> type = loader.loadClass(cellName);
        Class<?> activity = loader.loadClass("org.telegram.ui.DialogsActivity");
        Class<?> fixtureType = loader.loadClass(cellName + "$CustomDialog");
        Object fixture = fixtureType.getConstructor().newInstance();
        fixtureType.getField("id").setInt(fixture, 42);
        fixtureType.getField("name").set(fixture, "Card test chat");
        fixtureType.getField("message").set(fixture, "A local test message");
        fixtureType.getField("unread_count").setInt(fixture, 3);
        View cell = (View) type.getConstructor(activity, Context.class, boolean.class, boolean.class)
                .newInstance(null, app, false, false);
        type.getMethod("setDialog", fixtureType).invoke(cell, fixture);
        float density = app.getResources().getDisplayMetrics().density;
        int width = Math.round(360 * density);
        cell.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        cell.layout(0, 0, width, cell.getMeasuredHeight());
        Method ownsCard = type.getMethod("nabdhOwnsCard");
        Class<?> appearance = loader.loadClass("org.telegram.ui.Components.NabdhAppearancePrefs");
        Method chooseStyle = appearance.getMethod("setUiStyle", Context.class, int.class);
        Method currentStyle = appearance.getMethod("uiStyle");
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme");
        Object defaultTheme = theme.getMethod("getTheme", String.class).invoke(null, PERSISTED_THEME);
        if (defaultTheme == null || theme.getMethod("getCurrentTheme").invoke(null) != defaultTheme) {
            throw new AssertionError("Fresh installs must use the Soft Mint bundled theme");
        }
        if (app.getSharedPreferences("nabdh_appearance_packs_v1", Context.MODE_PRIVATE)
                .contains("ui_style_v2")) {
            throw new AssertionError("Default style check requires an install with no saved style");
        }
        if (!Integer.valueOf(3).equals(currentStyle.invoke(null))
                || !Boolean.TRUE.equals(ownsCard.invoke(cell))) {
            throw new AssertionError("Install with no saved style lost the default NabdhGram cards");
        }
        chooseStyle.invoke(null, app, 0);
        if (!Integer.valueOf(0).equals(currentStyle.invoke(null))
                || Boolean.TRUE.equals(ownsCard.invoke(cell))
                || !Boolean.TRUE.equals(type.getMethod("nabdhCanSwipe").invoke(cell))) {
            throw new AssertionError("Classic should preserve native rows and swipe eligibility");
        }
        cell.setTranslationX(-Math.round(80 * density));
        if (Boolean.TRUE.equals(ownsCard.invoke(cell))) {
            throw new AssertionError("Classic left swipe should retain native drawing");
        }
        cell.setTranslationX(Math.round(80 * density));
        if (!Boolean.TRUE.equals(ownsCard.invoke(cell))) {
            throw new AssertionError("Classic right swipe should use the rectangular tray");
        }
        cell.setTranslationX(0);
        exerciseBundledThemes(app, loader, appearance, chooseStyle);
        exerciseThemeImport(app, loader);
        chooseStyle.invoke(null, app, 3);
        if (!Boolean.TRUE.equals(ownsCard.invoke(cell))) {
            throw new AssertionError("Fixture does not use production card rendering");
        }
        exerciseSettingsRows(app, loader, density);
        exerciseSettingsCardAlignment(app, loader, density);
        exerciseLauncherIcons(app);
        exerciseNativeActions(loader, app);
        exerciseTray(cell, type, loader, width, density);
        exerciseController(cell, type, loader, width, density, app);
        Bitmap frame = Bitmap.createBitmap(width, cell.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            int offset = Math.round(110 * density);
            long[] frameTimes = new long[500];
            for (int cycle = 0; cycle < 500; cycle++) {
                long start = System.nanoTime();
                draw(cell, frame, 0, cycle == 0 ? "dialog-rest" : null, app);
                draw(cell, frame, offset, cycle == 0 ? "dialog-right" : null, app);
                draw(cell, frame, -offset, cycle == 0 ? "dialog-left" : null, app);
                frameTimes[cycle] = System.nanoTime() - start;
            }
            Arrays.sort(frameTimes);
            status("Three-frame software draw cycle, p50=" + frameTimes[250] / 1000
                    + "us p95=" + frameTimes[475] / 1000 + "us");
            draw(cell, frame, 0, "dialog-rest-after", app);
        } finally {
            cell.setTranslationX(0);
            frame.recycle();
        }
    }

    private void exerciseBundledThemes(Context app, ClassLoader loader, Class<?> appearance,
            Method chooseStyle) throws Exception {
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme");
        Class<?> themeInfo = loader.loadClass("org.telegram.ui.ActionBar.Theme$ThemeInfo");
        Method current = theme.getMethod("getCurrentTheme");
        Method apply = theme.getMethod("applyTheme", themeInfo, boolean.class, boolean.class);
        Method lookup = theme.getMethod("getTheme", String.class);
        Method active = theme.getMethod("getActiveTheme");
        Method hasWallpaper = theme.getMethod("hasWallpaperFromTheme");
        Method selectedStyle = appearance.getMethod("uiStyle");
        Object original = current.invoke(null);
        String[] names = {"Soft Mint", "Siri Glass Refined", "Gray Avalanche Sand", "Dark Glass"};
        Field sortIndex = themeInfo.getField("sortIndex");
        int previousOrder = Integer.MIN_VALUE;
        try {
            for (String name : names) {
                Object bundled = lookup.invoke(null, "NabdhGram • " + name);
                if (bundled == null) throw new AssertionError("Missing bundled theme: " + name);
                int order = sortIndex.getInt(bundled);
                if (order <= previousOrder) throw new AssertionError("Incorrect gallery order: " + name);
                previousOrder = order;
                apply.invoke(null, bundled, false, false);
                for (int style = 0; style < 4; style++) {
                    chooseStyle.invoke(null, app, style);
                    if (current.invoke(null) != bundled || active.invoke(null) != bundled
                            || !Boolean.TRUE.equals(hasWallpaper.invoke(null))
                            || !Integer.valueOf(style).equals(selectedStyle.invoke(null))) {
                        throw new AssertionError("Theme/style independence failed: " + name + "/" + style);
                    }
                }
            }
        } finally {
            apply.invoke(null, original, false, false);
        }
        if (current.invoke(null) != original) throw new AssertionError("Native theme restoration failed");
        status("Theme integration: four bundled themes applied and restored, 16 independent style combinations");
    }

    private void exerciseThemeImport(Context app, ClassLoader loader) throws Exception {
        Class<?> theme = loader.loadClass("org.telegram.ui.ActionBar.Theme");
        Class<?> remote = loader.loadClass("org.telegram.tgnet.TLRPC$TL_theme");
        Class<?> themeInfo = loader.loadClass("org.telegram.ui.ActionBar.Theme$ThemeInfo");
        Method preview = theme.getMethod("applyThemeFile", File.class, String.class,
                remote, boolean.class);
        Method current = theme.getMethod("getCurrentTheme");
        Method active = theme.getMethod("getActiveTheme");
        Method restore = theme.getMethod("applyPreviousTheme");
        Object before = current.invoke(null);
        Object activeBefore = active.invoke(null);
        File input = File.createTempFile("nabdh-theme-probe", ".attheme", app.getCacheDir());
        Object personalCopy = null;
        try {
            try (InputStream asset = app.getAssets().open("nabdh_soft_mint.attheme");
                    FileOutputStream destination = new FileOutputStream(input)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = asset.read(buffer)) != -1) destination.write(buffer, 0, count);
            }
            Object temporary = preview.invoke(null, input, "Local visual check", null, true);
            if (temporary == null || active.invoke(null) != temporary || current.invoke(null) != before) {
                throw new AssertionError("Verified theme copy could not enter native preview");
            }
            restore.invoke(null);
            if (current.invoke(null) != before || active.invoke(null) != activeBefore) {
                throw new AssertionError("Closing local preview did not restore the previous theme");
            }
            String copyName = input.getName();
            personalCopy = preview.invoke(null, input, copyName, null, false);
            if (personalCopy == null || current.invoke(null) != personalCopy
                    || theme.getMethod("getTheme", String.class).invoke(null, copyName) != personalCopy
                    || theme.getMethod("getTheme", String.class).invoke(null, PERSISTED_THEME) == personalCopy
                    || !Boolean.TRUE.equals(theme.getMethod("hasWallpaperFromTheme").invoke(null))) {
                throw new AssertionError("Native import did not create an independent theme with its wallpaper");
            }
            theme.getMethod("applyTheme", themeInfo, boolean.class, boolean.class)
                    .invoke(null, before, true, false);
            try (RandomAccessFile file = new RandomAccessFile(input, "rw")) {
                file.setLength(21L * 1024 * 1024);
            }
            if (preview.invoke(null, input, "Oversize fixture", null, true) != null
                    || current.invoke(null) != before || active.invoke(null) != activeBefore) {
                throw new AssertionError("Oversize theme reached native preview");
            }
        } finally {
            if (personalCopy != null) theme.getMethod("deleteTheme", themeInfo).invoke(null, personalCopy);
            input.delete();
        }
        status("Theme import: local preview, restoration, independent wallpaper copy and oversize rejection");
    }

    private void exerciseSettingsCardAlignment(Context app, ClassLoader loader, float density)
            throws Exception {
        Class<?> recycler = loader.loadClass("org.telegram.ui.Components.RecyclerListView");
        Object list = recycler.getConstructor(Context.class).newInstance(app);
        recycler.getMethod("setSections").invoke(list);
        int inset = (Integer) recycler.getMethod("getNabdhSectionInset").invoke(list);
        if (inset <= 0) throw new AssertionError("Missing native settings section inset");
        Class<?> surfaces = loader.loadClass("org.telegram.ui.Components.NabdhGlassRowDecoration");
        android.graphics.drawable.Drawable hero = (android.graphics.drawable.Drawable)
                surfaces.getMethod("newHeroBackground", int.class).invoke(null, inset);
        android.graphics.drawable.Drawable row = (android.graphics.drawable.Drawable)
                surfaces.getMethod("newCardBackground").invoke(null);
        int width = Math.round(360 * density);
        int height = Math.round(70 * density);
        Bitmap heroFrame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Bitmap rowFrame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            hero.setBounds(0, 0, width, height);
            row.setBounds(inset, 0, width - inset, height);
            hero.draw(new Canvas(heroFrame));
            row.draw(new Canvas(rowFrame));
            if (!heroFrame.sameAs(rowFrame) || (heroFrame.getPixel(width / 2, height / 2) >>> 24) == 0) {
                throw new AssertionError("Settings hero and native-inset rows have different painted bounds");
            }
        } finally {
            heroFrame.recycle();
            rowFrame.recycle();
        }
        status("Settings card alignment: hero and native-inset row have identical pixels");
    }

    private void exerciseLauncherIcons(Context app) throws Exception {
        android.content.pm.PackageManager manager = app.getPackageManager();
        String[] aliases = {"NabdhSilverCircleIcon", "NabdhDarkCircleIcon",
                "NabdhGlassCircleIcon", "NabdhIphoneIcon"};
        Bitmap frame = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(frame);
            for (String alias : aliases) {
                android.content.pm.ActivityInfo activity = manager.getActivityInfo(
                        new android.content.ComponentName(app.getPackageName(), "org.telegram.messenger." + alias),
                        android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS);
                android.graphics.drawable.Drawable icon = manager.getDrawable(
                        activity.packageName, activity.getIconResource(), activity.applicationInfo);
                if (!(icon instanceof android.graphics.drawable.AdaptiveIconDrawable)) {
                    throw new AssertionError("Missing Android adaptive icon for " + alias);
                }
                android.graphics.drawable.Drawable background =
                        ((android.graphics.drawable.AdaptiveIconDrawable) icon).getBackground();
                frame.eraseColor(0);
                background.setBounds(0, 0, 96, 96);
                background.draw(canvas);
                int[] samples = new int[96 * 96];
                frame.getPixels(samples, 0, 96, 0, 0, 96, 96);
                for (int pixel : samples) {
                    if ((pixel >>> 24) != 255) {
                        throw new AssertionError("Launcher can replace transparent backing for " + alias);
                    }
                }
                frame.eraseColor(0);
                icon.setBounds(0, 0, 96, 96);
                icon.draw(canvas);
                if ((frame.getPixel(48, 48) >>> 24) != 255) {
                    throw new AssertionError("Android icon center is incorrect for " + alias);
                }
            }
        } finally {
            frame.recycle();
        }
        status("Launcher aliases: four installed adaptive icons have opaque backing");
    }

    private void exerciseSettingsRows(Context app, ClassLoader loader, float density) throws Exception {
        Class<?> renderer = loader.loadClass("org.telegram.ui.Components.NabdhCompactSettings");
        Method row = renderer.getMethod("row", Context.class, LinearLayout.class, String.class,
                String.class, int.class, Runnable.class);
        Field rtl = loader.loadClass("org.telegram.messenger.LocaleController").getField("isRTL");
        boolean original = rtl.getBoolean(null);
        int icon = loader.loadClass("org.telegram.messenger.R$drawable").getField("settings_chat").getInt(null);
        int[] clicks = {0};
        try {
            for (boolean arabic : new boolean[]{false, true}) {
                rtl.setBoolean(null, arabic);
                LinearLayout screen = new LinearLayout(app);
                screen.setOrientation(LinearLayout.VERTICAL);
                String title = arabic ? "إدارة التخزين الذكية" : "Smart Storage";
                String summary = arabic ? "تعرض هذه الشاشة تفاصيل مساحة التخزين المحلية والوسائط وقواعد البيانات وملفات التطبيق الأخرى"
                        : "Inspect the local storage footprint for media, databases and other app files without deleting anything.";
                row.invoke(null, app, screen, title, summary, icon, (Runnable) () -> clicks[0]++);
                int width = Math.round(270 * density);
                screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                screen.layout(0, 0, width, screen.getMeasuredHeight());
                LinearLayout group = (LinearLayout) screen.getChildAt(0);
                LinearLayout option = (LinearLayout) group.getChildAt(0);
                View leading = option.getChildAt(0);
                View trailing = option.getChildAt(2);
                LinearLayout labels = (LinearLayout) option.getChildAt(1);
                TextView description = (TextView) labels.getChildAt(1);
                if (!((arabic ? trailing : leading) instanceof ImageView)
                        || leading.getRight() > labels.getLeft()
                        || labels.getRight() > trailing.getLeft()
                        || description.getLineCount() <= 2
                        || description.getLayout().getEllipsisCount(description.getLineCount() - 1) != 0
                        || !option.performClick()) {
                    throw new AssertionError("Settings row layout/action failed for RTL=" + arabic);
                }
            }
        } finally {
            rtl.setBoolean(null, original);
        }
        if (clicks[0] != 2) throw new AssertionError("Unexpected settings callback count");
        status("Nabdh settings: physical RTL/LTR placement, full summary and row callback verified");
    }

    private void status(String message) {
        Bundle status = new Bundle();
        status.putString("stream", "\n" + message + "\n");
        sendStatus(0, status);
    }

    private void exerciseNativeActions(ClassLoader loader, Context app) throws Exception {
        Class<?> controllerType = loader.loadClass("org.telegram.messenger.MessagesController");
        Class<?> configType = loader.loadClass("org.telegram.messenger.UserConfig");
        int account = configType.getField("selectedAccount").getInt(null);
        Object controller = controllerType.getMethod("getInstance", int.class).invoke(null, account);
        Object dialog = loader.loadClass("org.telegram.tlgen.TLGen_Dialog_dialog")
                .getConstructor().newInstance();
        long id = (Long) loader.loadClass("org.telegram.messenger.DialogObject")
                .getMethod("makeEncryptedDialogId", long.class).invoke(null, 42L);
        dialog.getClass().getField("id").setLong(dialog, id);
        Object dialogs = controllerType.getField("dialogs_dict").get(controller);
        Method put = dialogs.getClass().getMethod("put", long.class, Object.class);
        Method remove = dialogs.getClass().getMethod("remove", long.class);
        Method move = controllerType.getMethod("addDialogToFolder",
                long.class, int.class, int.class, long.class);
        Field folder = dialog.getClass().getField("folder_id");
        put.invoke(dialogs, id, dialog);
        try {
            for (int destination : new int[]{1, 0}) {
                if (((Integer) move.invoke(controller, id, destination, -1, 0L)) <= 0
                        || folder.getInt(dialog) != destination) {
                    throw new AssertionError("Native local folder move failed: " + destination);
                }
            }
            if (!Integer.valueOf(0).equals(move.invoke(controller, 777000L, 1, -1, 0L))) {
                throw new AssertionError("Telegram service dialog accepted for archive");
            }
            Class<?> peer = loader.loadClass("org.telegram.tlgen.TLGen_InputPeer");
            Method pin = controllerType.getMethod("pinDialog",
                    long.class, boolean.class, peer, long.class);
            Field pinned = dialog.getClass().getField("pinned");
            for (boolean expected : new boolean[]{true, false}) {
                if (!Boolean.TRUE.equals(pin.invoke(controller, id, expected, null, 0L))
                        || pinned.getBoolean(dialog) != expected) {
                    throw new AssertionError("Native pin transition failed");
                }
            }

            Class<?> notifications = loader.loadClass("org.telegram.messenger.NotificationsController");
            Object notifier = notifications.getMethod("getInstance", int.class).invoke(null, account);
            Method setMute = notifications.getMethod("setDialogNotificationsSettings",
                    long.class, long.class, int.class);
            Method isMuted = controllerType.getMethod("isDialogMuted", long.class, long.class);
            setMute.invoke(notifier, id, 0L, notifications.getField("SETTING_MUTE_FOREVER").getInt(null));
            if (!Boolean.TRUE.equals(isMuted.invoke(controller, id, 0L))) {
                throw new AssertionError("Native mute did not take effect");
            }
            setMute.invoke(notifier, id, 0L, notifications.getField("SETTING_MUTE_UNMUTE").getInt(null));
            if (!Boolean.FALSE.equals(isMuted.invoke(controller, id, 0L))) {
                throw new AssertionError("Native unmute did not take effect");
            }

            Class<?> reminder = loader.loadClass("org.telegram.ui.NabdhSwipeReminder");
            Method scheduled = reminder.getMethod("getScheduledTime", Context.class, int.class, long.class);
            Method cancelReminder = reminder.getMethod("cancel", Context.class, int.class, long.class);
            long when = System.currentTimeMillis() + 3_600_000L;
            try {
                reminder.getMethod("schedule", Context.class, int.class, long.class, long.class)
                        .invoke(null, app, account, id, when);
                if (!Long.valueOf(when).equals(scheduled.invoke(null, app, account, id))) {
                    throw new AssertionError("Reminder time was not stored");
                }
            } finally {
                cancelReminder.invoke(null, app, account, id);
            }
            if (!Long.valueOf(0).equals(scheduled.invoke(null, app, account, id))) {
                throw new AssertionError("Reminder time survived cancellation");
            }
            controllerType.getMethod("markDialogAsUnread", long.class, peer, long.class)
                    .invoke(controller, id, null, 0L);
            if (!dialog.getClass().getField("unread_mark").getBoolean(dialog)) {
                throw new AssertionError("Native unread mark was not applied");
            }
        } finally {
            remove.invoke(dialogs, id);
        }
        status("Native local states: archive, unarchive, service-chat rejection, pin, unpin, mute, unmute, reminder schedule/cancel and unread");
    }

    private void exerciseController(View cell, Class<?> type, ClassLoader loader, int width,
            float density, Context context) throws Exception {
        Class<?> recyclerType = loader.loadClass("androidx.recyclerview.widget.RecyclerView");
        ViewGroup recycler = (ViewGroup) recyclerType.getConstructor(Context.class).newInstance(context);
        Class<?> managerType = loader.loadClass("androidx.recyclerview.widget.RecyclerView$LayoutManager");
        Object manager = loader.loadClass("androidx.recyclerview.widget.LinearLayoutManager")
                .getConstructor(Context.class).newInstance(context);
        recyclerType.getMethod("setLayoutManager", managerType).invoke(recycler, manager);
        FrameLayout parent = new FrameLayout(context);
        parent.addView(recycler);
        int height = cell.getMeasuredHeight();
        recycler.layout(0, 0, width, height);
        recycler.addView(cell);
        cell.layout(0, 0, width, height);

        String controllerName = "org.telegram.ui.Components.NabdhSmartSwipeController";
        Class<?> controllerType = loader.loadClass(controllerName);
        Class<?> hostType = loader.loadClass(controllerName + "$Host");
        Class<?> callbackType = loader.loadClass(type.getName() + "$NabdhSmartAction");
        Method configure = type.getMethod("nabdhSetSmartSwipeActions", callbackType,
                boolean.class, boolean.class, boolean.class);
        int[] executions = new int[4];
        Object host = Proxy.newProxyInstance(loader, new Class<?>[]{hostType},
                (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "canBegin":
                        case "isEligible":
                            return true;
                        case "configure":
                            configure.invoke(arguments[0], arguments[1], false, false, false);
                            return true;
                        case "runAction":
                            executions[(Integer) arguments[1]]++;
                            return null;
                        default:
                            return null;
                    }
                });
        Object controller = controllerType.getConstructor(hostType).newInstance(host);
        Method intercept = controllerType.getMethod("onInterceptTouchEvent", recyclerType, MotionEvent.class);
        Method touch = controllerType.getMethod("onTouchEvent", recyclerType, MotionEvent.class);
        Method cancel = controllerType.getMethod("cancel");
        float x = Math.round(42 * density);
        float y = height / 2f;
        long down = SystemClock.uptimeMillis();
        try {
            if (event(intercept, controller, recycler, down, MotionEvent.ACTION_DOWN, x, y)
                    || event(intercept, controller, recycler, down, MotionEvent.ACTION_MOVE,
                        x, y + 32 * density)) {
                throw new AssertionError("Vertical gesture claimed by Smart Swipe");
            }
            for (int cycle = 0; cycle < 500; cycle++) {
                down = SystemClock.uptimeMillis();
                if (event(intercept, controller, recycler, down, MotionEvent.ACTION_DOWN, x, y)
                        || !event(intercept, controller, recycler, down, MotionEvent.ACTION_MOVE,
                            x + 120 * density, y)) {
                    throw new AssertionError("Horizontal gesture was misclassified");
                }
                event(touch, controller, recycler, down, MotionEvent.ACTION_MOVE, x + 212 * density, y);
                if (cell.getTranslationX() < 200 * density) {
                    throw new AssertionError("DialogCell did not move with the gesture");
                }
                event(touch, controller, recycler, down, MotionEvent.ACTION_CANCEL, x + 212 * density, y);
                cancel.invoke(controller);
                if (cell.getTranslationX() != 0 || Arrays.stream(executions).sum() != 0) {
                    throw new AssertionError("Cancellation left an offset or executed an action");
                }
            }
            Field trayField = type.getDeclaredField("nabdhSmartBar");
            trayField.setAccessible(true);
            ViewGroup tray = (ViewGroup) trayField.get(cell);
            for (int action = 0; action < 4; action++) {
                down = SystemClock.uptimeMillis();
                event(intercept, controller, recycler, down, MotionEvent.ACTION_DOWN, x, y);
                if (!event(intercept, controller, recycler, down, MotionEvent.ACTION_MOVE,
                        x + 212 * density, y)) {
                    throw new AssertionError("Could not reveal action tray");
                }
                event(touch, controller, recycler, down, MotionEvent.ACTION_UP, x + 212 * density, y);
                View button = tray.getChildAt(action);
                float buttonX = tray.getLeft() + (button.getLeft() + button.getRight()) / 2f;
                float buttonY = tray.getTop() + (button.getTop() + button.getBottom()) / 2f;
                down = SystemClock.uptimeMillis();
                if (!event(intercept, controller, recycler, down, MotionEvent.ACTION_DOWN, buttonX, buttonY)) {
                    throw new AssertionError("Tray did not claim action tap");
                }
                event(touch, controller, recycler, down, MotionEvent.ACTION_UP, buttonX, buttonY);
                event(touch, controller, recycler, down, MotionEvent.ACTION_UP, buttonX, buttonY);
                if (executions[action] != 1 || Arrays.stream(executions).sum() != action + 1) {
                    throw new AssertionError("Missing, duplicate or incorrect action: " + action);
                }
                cancel.invoke(controller);
            }
        } finally {
            cancel.invoke(controller);
            recycler.removeView(cell);
        }
    }

    private boolean event(Method method, Object controller, View recycler, long down,
            int action, float x, float y) throws Exception {
        MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        try {
            return Boolean.TRUE.equals(method.invoke(controller, recycler, event));
        } finally {
            event.recycle();
        }
    }

    private void exerciseTray(View cell, Class<?> type, ClassLoader loader, int width,
            float density) throws Exception {
        Class<?> callbackType = loader.loadClass(type.getName() + "$NabdhSmartAction");
        Method configure = type.getMethod("nabdhSetSmartSwipeActions", callbackType,
                boolean.class, boolean.class, boolean.class);
        Method hit = type.getMethod("nabdhSmartActionAt", float.class, float.class);
        Method perform = type.getMethod("nabdhPerformSmartAction", int.class);
        Method clear = type.getMethod("nabdhClearSmartSwipeActions");
        Field trayField = type.getDeclaredField("nabdhSmartBar");
        trayField.setAccessible(true);
        ViewGroup tray = (ViewGroup) trayField.get(cell);
        Field rtl = loader.loadClass("org.telegram.messenger.LocaleController").getField("isRTL");
        boolean originalDirection = rtl.getBoolean(null);
        int[] calls = new int[4];
        Object callback = Proxy.newProxyInstance(loader, new Class<?>[]{callbackType},
                (proxy, method, arguments) -> {
                    if ("onAction".equals(method.getName())) {
                        calls[(Integer) arguments[0]]++;
                    }
                    return null;
                });
        try {
            for (boolean direction : new boolean[]{false, true}) {
                rtl.setBoolean(null, direction);
                configure.invoke(cell, callback, true, true, true);
                cell.setTranslationX((float) Math.ceil(212 * density));
                // An unattached DialogCell does not propagate requestLayout().
                // Force a new layout to exercise the tray after changing direction.
                cell.forceLayout();
                cell.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                cell.layout(0, 0, width, cell.getMeasuredHeight());
                int previousCenter = direction ? Integer.MAX_VALUE : Integer.MIN_VALUE;
                int expectedCalls = direction ? 2 : 1;
                for (int action = 0; action < 4; action++) {
                    View button = tray.getChildAt(action);
                    int center = (button.getLeft() + button.getRight()) / 2;
                    if (direction ? center >= previousCenter : center <= previousCenter) {
                        throw new AssertionError("Incorrect direction for action " + action);
                    }
                    previousCenter = center;
                    float x = tray.getLeft() + center;
                    float y = tray.getTop() + (button.getTop() + button.getBottom()) / 2f;
                    if (!Integer.valueOf(action).equals(hit.invoke(cell, x, y))) {
                        throw new AssertionError("Incorrect hit for action " + action);
                    }
                    perform.invoke(cell, action);
                    if (calls[action] != expectedCalls) {
                        throw new AssertionError("Incorrect dispatch for action " + action);
                    }
                    cell.setTranslationX(center / 2f);
                    if (!Integer.valueOf(-1).equals(hit.invoke(cell, x, y))) {
                        throw new AssertionError("Clipped action remains interactive");
                    }
                    cell.setTranslationX((float) Math.ceil(212 * density));
                }
                clear.invoke(cell);
                perform.invoke(cell, 0);
                if (calls[0] != expectedCalls) {
                    throw new AssertionError("Cleared action remains interactive");
                }
                cell.setTranslationX(0);
            }
        } finally {
            rtl.setBoolean(null, originalDirection);
            clear.invoke(cell);
            cell.setTranslationX(0);
        }
    }

    private void draw(View cell, Bitmap frame, float offset, String evidence, Context app)
            throws Exception {
        cell.setTranslationX(offset);
        frame.eraseColor(0);
        cell.draw(new Canvas(frame));
        int middle = frame.getHeight() / 2;
        if (frame.getPixel(0, middle) != 0
                || frame.getPixel(frame.getWidth() - 1, middle) != 0
                || frame.getPixel(frame.getWidth() / 2, 0) != 0) {
            throw new AssertionError("Card painted into a gutter at offset " + offset);
        }
        if ((frame.getPixel(frame.getWidth() / 2, middle) >>> 24) == 0) {
            throw new AssertionError("Empty card viewport at offset " + offset);
        }
        if (evidence != null) {
            try (FileOutputStream output = app.openFileOutput(evidence + ".png", 0)) {
                if (!frame.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new AssertionError("Unable to save " + evidence);
                }
            }
        }
    }
}
