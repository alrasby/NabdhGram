package org.telegram.ui.Components;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.NabdhStrings;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

/** User-authored text only. Model setup is explicit, and translation uses installed models. */
public final class NabdhOfflineTranslationActivity extends BaseFragment {
    private static final int MAX_INPUT_LENGTH = 4000;
    private String source;
    private String target;
    private EditText input;
    private TextView output;
    private TextView status;
    private CheckBox authored;
    private Button sourceButton;
    private Button targetButton;
    private Button downloadButton;
    private Button translateButton;
    private Button modelsButton;
    private Translator running;
    private boolean busy;
    private int operation;
    private final boolean presetPair;
    public enum Provider { DEVICE, MICROSOFT, DEEPL, YANDEX }
    private final Provider provider;
    private EditText apiKey;
    private EditText azureRegion;
    private Call remoteCall;

    private static final class TranslationHttpClient {
        static final OkHttpClient INSTANCE = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false)
                .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .build();
    }

    public NabdhOfflineTranslationActivity() {
        this(null, null);
    }

    public NabdhOfflineTranslationActivity(String source, String target) {
        this(source, target, Provider.DEVICE);
    }

    public NabdhOfflineTranslationActivity(Provider provider) {
        this(null, null, provider);
    }

    private NabdhOfflineTranslationActivity(String source, String target, Provider provider) {
        this.provider = provider;
        this.source = source;
        this.target = target;
        presetPair = source != null && target != null;
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(label(context, switch (provider) {
            case MICROSOFT -> R.string.NabdhMicrosoftTranslator;
            case DEEPL -> R.string.NabdhDeepLTranslator;
            case YANDEX -> R.string.NabdhYandexTranslator;
            case DEVICE -> R.string.NabdhOfflineTitle;
        }));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        if (source == null) source = defaultSource();
        if (target == null) target = defaultTarget(source);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        int padding = AndroidUtilities.dp(18);
        root.setPadding(padding, padding, padding, padding);
        root.addView(text(context, label(context, switch (provider) {
            case MICROSOFT -> R.string.NabdhMicrosoftIntro;
            case DEEPL -> R.string.NabdhDeepLIntro;
            case YANDEX -> R.string.NabdhYandexIntro;
            case DEVICE -> R.string.NabdhOfflineIntro;
        })));

        if (presetPair) {
            root.addView(text(context, label(context, R.string.NabdhReadFrom) + " · " + languageName(source)));
            root.addView(text(context, label(context, R.string.NabdhReadTo) + " · " + languageName(target)));
        } else {
            sourceButton = button(root, R.string.NabdhReadFrom, () -> chooseLanguage(true));
            targetButton = button(root, R.string.NabdhReadTo, () -> chooseLanguage(false));
            updateLanguages(context);
        }
        if (provider == Provider.DEVICE) {
            downloadButton = button(root, R.string.NabdhOfflineDownload, this::confirmDownload);
            modelsButton = button(root, R.string.NabdhOfflineModels, this::showDownloadedModels);
        } else {
            apiKey = credential(root, switch (provider) {
                case MICROSOFT -> R.string.NabdhMicrosoftKey;
                case DEEPL -> R.string.NabdhDeepLKey;
                case YANDEX -> R.string.NabdhYandexKey;
                case DEVICE -> throw new IllegalStateException("Local translator has no API key");
            }, true);
            if (provider == Provider.MICROSOFT) {
                azureRegion = credential(root, R.string.NabdhMicrosoftRegion, false);
            }
        }

        input = new EditText(context);
        NabdhToolUi.styleInput(context, input);
        input.setHint(label(context, R.string.NabdhOfflineInput));
        input.setMinLines(4);
        input.setMaxLines(8);
        input.setSaveEnabled(false);
        input.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_INPUT_LENGTH)});
        root.addView(input, new LinearLayout.LayoutParams(-1, -2));

        authored = new CheckBox(context);
        authored.setText(label(context, R.string.NabdhPersonalAttest));
        authored.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        root.addView(authored);
        translateButton = button(root, switch (provider) {
            case MICROSOFT -> R.string.NabdhMicrosoftTranslate;
            case DEEPL -> R.string.NabdhDeepLTranslate;
            case YANDEX -> R.string.NabdhYandexTranslate;
            case DEVICE -> R.string.NabdhOfflineTranslate;
        }, this::translate);
        status = text(context, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        output = text(context, "");
        output.setTextIsSelectable(true);
        output.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        root.addView(output);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                authored.setChecked(false);
                output.setText("");
            }
            @Override public void afterTextChanged(Editable text) {}
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(root);
        fragmentView = scroll;
        return scroll;
    }

    private EditText credential(LinearLayout layout, int hint, boolean password) {
        Context context = layout.getContext();
        EditText field = new EditText(context);
        NabdhToolUi.styleInput(context, field);
        field.setSingleLine(true);
        field.setSaveEnabled(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | (password
                ? android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                : android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        field.setHint(label(context, hint));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        layout.addView(field);
        return field;
    }

    private Button button(LinearLayout layout, int title, Runnable action) {
        Context context = layout.getContext();
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(label(context, title));
        NabdhToolUi.styleButton(context, button);
        button.setOnClickListener(view -> action.run());
        layout.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private TextView text(Context context, String value) {
        TextView text = new TextView(context);
        text.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        text.setTextSize(16);
        text.setText(value);
        return text;
    }

    private static String label(Context context, int resource) {
        return NabdhStrings.get(context, resource);
    }

    public static String defaultSource() {
        return LocaleController.isRTL ? TranslateLanguage.ARABIC : TranslateLanguage.ENGLISH;
    }

    public static String defaultTarget(String source) {
        return TranslateLanguage.ARABIC.equals(source) ? TranslateLanguage.ENGLISH : TranslateLanguage.ARABIC;
    }

    public static String languageName(String code) {
        Locale language = Locale.forLanguageTag(code);
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        return language.getDisplayLanguage(locale == null ? Locale.getDefault() : locale);
    }

    public static ArrayList<String> languages() {
        var result = new ArrayList<>(TranslateLanguage.getAllLanguages());
        result.sort(Comparator.comparing(NabdhOfflineTranslationActivity::languageName,
                java.text.Collator.getInstance(Locale.getDefault())));
        return result;
    }

    private void updateLanguages(Context context) {
        sourceButton.setText(label(context, R.string.NabdhReadFrom) + " · " + languageName(source));
        targetButton.setText(label(context, R.string.NabdhReadTo) + " · " + languageName(target));
    }

    private void chooseLanguage(boolean from) {
        Context context = getParentActivity();
        if (context == null || busy) return;
        var languages = languages();
        if (provider == Provider.DEEPL) {
            Set<String> supported = Set.of("ar", "bg", "cs", "da", "de", "el", "en", "es", "et", "fi", "fr",
                    "hu", "id", "it", "ja", "ko", "lt", "lv", "nl", "pl", "pt", "ro", "ru", "sk", "sl",
                    "sv", "th", "tr", "uk", "vi", "zh");
            languages.removeIf(code -> !supported.contains(code));
        }
        CharSequence[] items = new CharSequence[languages.size()];
        for (int i = 0; i < items.length; i++) items[i] = languageName(languages.get(i));
        showDialog(new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(label(context, from ? R.string.NabdhReadFrom : R.string.NabdhReadTo))
                .setItems(items, (dialog, which) -> {
                    if (from) source = languages.get(which);
                    else target = languages.get(which);
                    output.setText("");
                    status.setText("");
                    updateLanguages(context);
                }).create());
    }

    private boolean distinct() {
        if (!TextUtils.equals(source, target)) return true;
        status.setText(label(status.getContext(), R.string.NabdhReadSameLanguage));
        return false;
    }

    private void confirmDownload() {
        Context context = getParentActivity();
        if (context == null || busy || !distinct()) return;
        showDialog(new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(label(context, R.string.NabdhOfflineDownload))
                .setMessage(label(context, R.string.NabdhOfflineDownloadConsent))
                .setNegativeButton(label(context, R.string.NabdhV1Close), null)
                .setPositiveButton(label(context, R.string.NabdhOfflineDownload), (dialog, which) -> download())
                .create());
    }

    private Translator makeTranslator() {
        return Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build());
    }

    private void download() {
        if (busy) return;
        int token = start(R.string.NabdhOfflineDownloading);
        try {
            running = makeTranslator();
            running.downloadModelIfNeeded(new DownloadConditions.Builder().requireWifi().build())
                    .addOnCompleteListener(task -> complete(token, task.isSuccessful()
                            ? R.string.NabdhOfflineReady : R.string.NabdhOfflineDownloadFailed));
        } catch (RuntimeException unavailable) {
            complete(token, R.string.NabdhOfflineDownloadFailed);
        }
    }

    private void translate() {
        if (busy || !distinct()) return;
        String original = input.getText().toString().trim();
        if (original.isEmpty() || !authored.isChecked()) {
            status.setText(label(status.getContext(), R.string.NabdhOfflineConfirmInput));
            return;
        }
        output.setText("");
        if (provider != Provider.DEVICE) {
            translateRemotely(original);
            return;
        }
        int token = start(R.string.NabdhPersonalWorking);
        try {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                    .addOnCompleteListener(task -> {
                        if (!live(token)) return;
                        if (!task.isSuccessful()) {
                            complete(token, R.string.NabdhOfflineFailed);
                            return;
                        }
                        Set<TranslateRemoteModel> models = task.getResult();
                        if (!hasModel(models, source) || !hasModel(models, target)) {
                            complete(token, R.string.NabdhOfflineNeedModels);
                            return;
                        }
                        translateWithInstalledModels(token, original);
                    });
        } catch (RuntimeException unavailable) {
            complete(token, R.string.NabdhOfflineFailed);
        }
    }

    private void translateRemotely(String text) {
        String key = apiKey.getText().toString().trim();
        String region = azureRegion == null ? "" : azureRegion.getText().toString().trim();
        if (!key.matches("[A-Za-z0-9._~+/=:-]{16,100}") || !region.matches("[A-Za-z0-9-]{0,40}")) {
            status.setText(label(status.getContext(), switch (provider) {
                case MICROSOFT -> R.string.NabdhMicrosoftNeedKey;
                case DEEPL -> R.string.NabdhDeepLNeedKey;
                case YANDEX -> R.string.NabdhYandexNeedKey;
                case DEVICE -> throw new IllegalStateException("Local translator has no API key");
            }));
            return;
        }
        int token = start(R.string.NabdhPersonalWorking);
        try {
            Request request = switch (provider) {
                case MICROSOFT -> microsoftRequest(text, key, region);
                case DEEPL -> deepLRequest(text, key);
                case YANDEX -> yandexRequest(text, key);
                case DEVICE -> throw new IllegalStateException("Local translator makes no remote request");
            };
            remoteCall = TranslationHttpClient.INSTANCE.newCall(request);
            remoteCall.enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException failure) {
                    AndroidUtilities.runOnUIThread(() -> finishRemote(token, text, null));
                }

                @Override public void onResponse(Call call, Response response) {
                    String translated = null;
                    try (response) {
                        if (response.isSuccessful()) {
                            String body = response.peekBody(65536).string();
                            JSONObject result = provider == Provider.MICROSOFT
                                    ? new JSONArray(body).getJSONObject(0) : new JSONObject(body);
                            translated = result.getJSONArray("translations").getJSONObject(0).getString("text");
                        }
                    } catch (IOException | org.json.JSONException unavailable) {
                        // The request and response can contain private text and credentials.
                    }
                    String result = translated;
                    AndroidUtilities.runOnUIThread(() -> finishRemote(token, text, result));
                }
            });
        } catch (RuntimeException | org.json.JSONException unavailable) {
            finishRemote(token, text, null);
        }
    }

    private Request microsoftRequest(String text, String key, String region) throws org.json.JSONException {
        HttpUrl endpoint = new HttpUrl.Builder().scheme("https")
                .host("api.cognitive.microsofttranslator.com").addPathSegment("translate")
                .addQueryParameter("api-version", "3.0")
                .addQueryParameter("from", "zh".equals(source) ? "zh-Hans" : source)
                .addQueryParameter("to", "zh".equals(target) ? "zh-Hans" : target).build();
        String payload = new JSONArray().put(new JSONObject().put("Text", text)).toString();
        Request.Builder request = new Request.Builder().url(endpoint)
                .header("Ocp-Apim-Subscription-Key", key)
                .post(RequestBody.create(payload, MediaType.get("application/json; charset=utf-8")));
        if (!region.isEmpty()) request.header("Ocp-Apim-Subscription-Region", region);
        return request.build();
    }

    private Request deepLRequest(String text, String key) throws org.json.JSONException {
        String host = key.endsWith(":fx") ? "api-free.deepl.com" : "api.deepl.com";
        String targetLanguage = switch (target) {
            case "en" -> "EN-US";
            case "pt" -> "PT-PT";
            case "zh" -> "ZH-HANS";
            default -> target.toUpperCase(Locale.ROOT);
        };
        String payload = new JSONObject().put("text", new JSONArray().put(text))
                .put("source_lang", source.toUpperCase(Locale.ROOT))
                .put("target_lang", targetLanguage).toString();
        return new Request.Builder().url("https://" + host + "/v2/translate")
                .header("Authorization", "DeepL-Auth-Key " + key)
                .post(RequestBody.create(payload, MediaType.get("application/json; charset=utf-8"))).build();
    }

    private Request yandexRequest(String text, String key) throws org.json.JSONException {
        String payload = new JSONObject().put("texts", new JSONArray().put(text))
                .put("sourceLanguageCode", source)
                .put("targetLanguageCode", target)
                .put("format", "PLAIN_TEXT").toString();
        return new Request.Builder().url("https://translate.api.cloud.yandex.net/translate/v2/translate")
                .header("Authorization", "Api-Key " + key)
                .post(RequestBody.create(payload, MediaType.get("application/json; charset=utf-8"))).build();
    }

    private void finishRemote(int token, String text, String translation) {
        if (!live(token)) return;
        remoteCall = null;
        if (translation != null && text.equals(input.getText().toString().trim()) && authored.isChecked()) {
            output.setText(translation);
        }
        int error = switch (provider) {
            case MICROSOFT -> R.string.NabdhMicrosoftFailed;
            case DEEPL -> R.string.NabdhDeepLFailed;
            case YANDEX -> R.string.NabdhYandexFailed;
            case DEVICE -> throw new IllegalStateException("Local translator has no remote result");
        };
        complete(token, translation == null ? error : 0);
    }

    private static boolean hasModel(Set<TranslateRemoteModel> models, String language) {
        if (TranslateLanguage.ENGLISH.equals(language)) return true;
        for (TranslateRemoteModel model : models) if (language.equals(model.getLanguage())) return true;
        return false;
    }

    private void translateWithInstalledModels(int token, String text) {
        try {
            running = makeTranslator();
            running.translate(text).addOnCompleteListener(task -> {
                if (!live(token)) return;
                if (task.isSuccessful() && text.equals(input.getText().toString().trim()) && authored.isChecked()) {
                    output.setText(task.getResult());
                }
                complete(token, task.isSuccessful() ? 0 : R.string.NabdhOfflineFailed);
            });
        } catch (RuntimeException unavailable) {
            complete(token, R.string.NabdhOfflineFailed);
        }
    }

    private void showDownloadedModels() {
        if (busy) return;
        int token = start(R.string.NabdhPersonalWorking);
        try {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                    .addOnCompleteListener(task -> {
                        if (!live(token)) return;
                        complete(token, task.isSuccessful() ? 0 : R.string.NabdhOfflineFailed);
                        if (!task.isSuccessful() || !isLastFragment()) return;
                        if (task.getResult().isEmpty()) {
                            status.setText(label(status.getContext(), R.string.NabdhOfflineNoModels));
                            return;
                        }
                        ArrayList<TranslateRemoteModel> models = new ArrayList<>(task.getResult());
                        models.sort(Comparator.comparing(TranslateRemoteModel::getLanguage));
                        CharSequence[] items = new CharSequence[models.size()];
                        for (int i = 0; i < items.length; i++) {
                            items[i] = languageName(models.get(i).getLanguage());
                        }
                        Context context = getParentActivity();
                        showDialog(new AlertDialog.Builder(context, getResourceProvider())
                                .setTitle(label(context, R.string.NabdhOfflineModels))
                                .setItems(items, (dialog, which) -> AndroidUtilities.runOnUIThread(
                                        () -> confirmDelete(models.get(which))))
                                .create());
                    });
        } catch (RuntimeException unavailable) {
            complete(token, R.string.NabdhOfflineFailed);
        }
    }

    private void confirmDelete(TranslateRemoteModel model) {
        Context context = getParentActivity();
        if (context == null || !isLastFragment() || busy) return;
        showDialog(new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(label(context, R.string.NabdhOfflineDelete))
                .setMessage(languageName(model.getLanguage()))
                .setNegativeButton(label(context, R.string.NabdhV1Close), null)
                .setPositiveButton(label(context, R.string.NabdhOfflineDelete), (dialog, which) -> {
                    int token = start(R.string.NabdhPersonalWorking);
                    try {
                        RemoteModelManager.getInstance().deleteDownloadedModel(model)
                                .addOnCompleteListener(task -> complete(token, task.isSuccessful()
                                        ? R.string.NabdhOfflineDeleted : R.string.NabdhOfflineFailed));
                    } catch (RuntimeException unavailable) {
                        complete(token, R.string.NabdhOfflineFailed);
                    }
                }).create());
    }

    private int start(int message) {
        status.setText(label(status.getContext(), message));
        setBusy(true);
        return ++operation;
    }

    private boolean live(int token) { return busy && token == operation && getParentActivity() != null; }

    private void complete(int token, int message) {
        if (!live(token)) return;
        closeTranslator();
        setBusy(false);
        status.setText(message == 0 ? "" : label(status.getContext(), message));
    }

    private void setBusy(boolean value) {
        busy = value;
        if (sourceButton != null) sourceButton.setEnabled(!value);
        if (targetButton != null) targetButton.setEnabled(!value);
        if (downloadButton != null) downloadButton.setEnabled(!value);
        if (modelsButton != null) modelsButton.setEnabled(!value);
        if (apiKey != null) apiKey.setEnabled(!value);
        if (azureRegion != null) azureRegion.setEnabled(!value);
        translateButton.setEnabled(!value);
    }

    private void closeTranslator() {
        if (running != null) {
            running.close();
            running = null;
        }
    }

    @Override
    public void onFragmentDestroy() {
        operation++;
        if (remoteCall != null) remoteCall.cancel();
        remoteCall = null;
        if (apiKey != null) apiKey.setText("");
        closeTranslator();
        if (input != null) input.setText("");
        if (output != null) output.setText("");
        super.onFragmentDestroy();
    }
}
