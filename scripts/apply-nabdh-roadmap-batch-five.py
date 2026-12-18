#!/usr/bin/env python3
"""Integrate batch five with the pinned media and transfer implementations."""
from pathlib import Path
import sys
from xml.sax.saxutils import escape

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
telegram = root / "java/org/telegram"
settings = telegram / "ui/NabdhGramFeatureCategoryActivity.java"
templates = Path(__file__).resolve().parents[1] / "overlay/java"


def edit(path, *changes):
    source = path.read_text(encoding="utf-8")
    for anchor, replacement in changes:
        if source.count(anchor) != 1:
            raise SystemExit(f"{path.name}: Batch 5 anchor changed: {anchor[:96]}")
        source = source.replace(anchor, replacement, 1)
    path.write_text(source, encoding="utf-8")


load = telegram / "messenger/FileLoadOperation.java"
source = load.read_text(encoding="utf-8")
start = source.index("    protected void startDownloadRequest(int useConnectionType) {")
end = source.index("        if (downloadRequestPacer != null) {", start)
section = source[start:end].replace("currentMaxDownloadRequests", "requestLimit")
anchor = "        if (paused || reuploadingCdn || state != stateDownloading || requestingReference ||"
section = section.replace(anchor, """        int requestLimit = currentMaxDownloadRequests;
        if (!isStory && streamPriorityStartOffset == 0 && !isPreloadVideoOperation
                && ApplicationLoader.isConnectionSlow()) {
            int slowLimit = getPriority() >= FileLoaderPriorityQueue.PRIORITY_VALUE_MAX ? 2 : 1;
            requestLimit = Math.min(requestLimit, slowLimit);
        }
""" + anchor)
load.write_text(source[:start] + section + source[end:], encoding="utf-8")

upload = telegram / "messenger/FileUploadOperation.java"
source = upload.read_text(encoding="utf-8")
start = source.index("    protected void onNetworkChanged(final boolean slow) {")
end = source.index("    public void cancel() {", start)
edit(upload, (source[start:end], """    protected void onNetworkChanged(final boolean slow) {
        Utilities.stageQueue.postRunnable(() -> {
            if (state != 1 || slowNetwork == slow) return;
            slowNetwork = slow;
            // Keep the server file ID, part boundaries and encryption state.
            // Outstanding requests finish and the window applies to new parts.
            if (stream != null) startUploadRequests();
        });
    }

"""),
    ("while (state == 1 && currentUploadRequetsCount < maxRequestsCount)",
     "while (state == 1 && currentUploadRequetsCount < requestWindow())"),
    ("""    private void startUploadRequest() {
        if (state != 1) {""", """    private int requestWindow() {
        if (!slowNetwork) return maxRequestsCount;
        int slowWindow = Math.max(1, maxUploadingSlowNetworkKBytes * 1024 / uploadChunkSize);
        return Math.min(maxRequestsCount, slowWindow);
    }

    private void startUploadRequest() {
        if (state != 1 || (stream != null && currentUploadRequetsCount >= requestWindow())) {"""),
    ("Math.max(1, (slowNetwork ? maxUploadingSlowNetworkKBytes : maxUploadingKBytes) / uploadChunkSize)",
     "Math.max(1, maxUploadingKBytes / uploadChunkSize)"),
    ("""            if (currentUploadRequetsCount < maxRequestsCount) {
                startUploadRequest();
            }""", """            startUploadRequests();"""),
    ("} else if (currentUploadRequetsCount < maxRequestsCount) {", "} else {"),
    ("        editor.putLong(fileKey + \"_id\", currentFileId);",
     """        editor.putLong(fileKey + "_id", currentFileId);
        editor.putInt(fileKey + "_part_size", uploadChunkSize);
        editor.putLong(fileKey + "_mtime", new File(uploadingFilePath).lastModified());"""),
    ("""                    if (!rewrite && date != 0) {""",
     """                    if (preferences.getInt(fileKey + "_part_size", 0) != uploadChunkSize
                            || preferences.getLong(fileKey + "_mtime", -1) != cacheFile.lastModified()
                            || uploadedSize <= 0 || uploadedSize >= totalFileSize
                            || uploadedSize % uploadChunkSize != 0
                            || currentFileId == 0) {
                        rewrite = true;
                    }
                    if (!rewrite && date != 0) {"""),
    ("    private int operationGuid;\n", ""),
    ("        final int currentOperationGuid = operationGuid;\n", ""),
    ("            if (currentOperationGuid != operationGuid) {", "            if (state != 1) {"),
    ("final long currentRequestBytesOffset = currentRequestPartNum + currentRequestBytes;",
     "final long currentRequestBytesOffset = readBytesCount;"))
anchor = '                remove(fileKey + "_uploaded").'
edit(upload, (anchor, anchor + '\n                remove(fileKey + "_part_size").\n                remove(fileKey + "_mtime").'))

media = telegram / "messenger/MediaController.java"
edit(media, ("""    public float getPlaybackSpeed(boolean music) {
        return music ? currentMusicPlaybackSpeed : currentPlaybackSpeed;
    }""", """    public float nabdhVoiceSpeed() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nabdhgram_audio", Context.MODE_PRIVATE)
                .getFloat("voice_message_speed", currentPlaybackSpeed);
    }

    public void nabdhSetNextVoiceSpeed(float speed) {
        ApplicationLoader.applicationContext.getSharedPreferences("nabdhgram_audio", Context.MODE_PRIVATE)
                .edit().putFloat("voice_message_speed", speed).apply();
        if (audioPlayer != null && playingMessageObject != null && playingMessageObject.isVoice()) {
            audioPlayer.setPlaybackSpeed(speed);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.messagePlayingSpeedChanged);
        }
    }

    public float getPlaybackSpeed(boolean music) {
        if (!music && playingMessageObject != null && playingMessageObject.isVoice()) return nabdhVoiceSpeed();
        return music ? currentMusicPlaybackSpeed : currentPlaybackSpeed;
    }"""),
    ("""            currentPlaybackSpeed = speed;
            if""", """            currentPlaybackSpeed = speed;
            if (playingMessageObject != null && playingMessageObject.isVoice()) {
                SharedPreferences audioPrefs = ApplicationLoader.applicationContext.getSharedPreferences(
                        "nabdhgram_audio", Context.MODE_PRIVATE);
                if (audioPrefs.contains("voice_message_speed")) {
                    audioPrefs.edit().putFloat("voice_message_speed", speed).apply();
                }
            }
            if"""),
    ("""                    if (Math.abs(currentPlaybackSpeed - 1.0f) > 0.001f) {
                        audioPlayer.setPlaybackSpeed(Math.round(currentPlaybackSpeed * 10f) / 10f);
                    }""", """                    float voiceSpeed = nabdhVoiceSpeed();
                    if (Math.abs(voiceSpeed - 1.0f) > 0.001f) {
                        audioPlayer.setPlaybackSpeed(Math.round(voiceSpeed * 10f) / 10f);
                    }"""),
    ("""                            .getBoolean("voice_boost_enabled", false));""",
     """                            .getBoolean("voice_boost_enabled", false));
                audioPlayer.nabdhEnableSpeechClarity(messageObject.isVoice()
                        && ApplicationLoader.applicationContext.getSharedPreferences(
                            "nabdhgram_audio", Context.MODE_PRIVATE)
                            .getBoolean("speech_clarity_enabled", false));"""))

player = telegram / "ui/Components/VideoPlayer.java"
edit(player, ("""    @Override
    public void onAudioSessionIdChanged(int audioSessionId) {""", """    private boolean nabdhSpeechClarity;
    private android.media.audiofx.Equalizer nabdhSpeechEqualizer;
    private int nabdhSpeechSession;

    public void nabdhEnableSpeechClarity(boolean enabled) {
        nabdhSpeechClarity = enabled;
        if (!enabled) nabdhReleaseSpeechClarity();
    }

    private void nabdhReleaseSpeechClarity() {
        if (nabdhSpeechEqualizer != null) {
            try { nabdhSpeechEqualizer.release(); } catch (RuntimeException ignored) { }
            nabdhSpeechEqualizer = null;
        }
        nabdhSpeechSession = 0;
    }

    private void nabdhAttachSpeechClarity(int sessionId) {
        if (!nabdhSpeechClarity || sessionId <= 0
                || (nabdhSpeechEqualizer != null && nabdhSpeechSession == sessionId)) return;
        nabdhReleaseSpeechClarity();
        try {
            nabdhSpeechEqualizer = new android.media.audiofx.Equalizer(0, sessionId);
            short[] range = nabdhSpeechEqualizer.getBandLevelRange();
            short bands = nabdhSpeechEqualizer.getNumberOfBands();
            for (short band = 0; band < bands; band++) {
                int hz = nabdhSpeechEqualizer.getCenterFreq(band) / 1000;
                // Attenuate low rumble and keep the speech bands at unity.
                int gain = hz <= 250 ? -400 : hz >= 6500 ? -200 : 0;
                nabdhSpeechEqualizer.setBandLevel(band,
                        (short) Math.max(range[0], Math.min(range[1], gain)));
            }
            if (nabdhSpeechEqualizer.setEnabled(true) == android.media.audiofx.AudioEffect.SUCCESS) {
                nabdhSpeechSession = sessionId;
            } else {
                nabdhReleaseSpeechClarity();
            }
        } catch (RuntimeException unavailable) {
            nabdhReleaseSpeechClarity();
        }
    }

    @Override
    public void onAudioSessionIdChanged(int audioSessionId) {
        nabdhAttachSpeechClarity(audioSessionId);"""),
    ("""    public void releasePlayer(boolean async) {
        nabdhReleaseVoiceBoost();""", """    public void releasePlayer(boolean async) {
        nabdhReleaseSpeechClarity();
        nabdhReleaseVoiceBoost();"""))

# Account and native UI are kept in the existing settings category.
anchor = """        if (featureId == 402) {
            addNabdhVoiceBoost(context, content);
        }"""
edit(settings, (anchor, """        if (featureId == 402) {
            addNabdhVoiceBoost(context, content);
            nabdhV1Button(context, content, R.string.NabdhVoiceSpeed,
                    () -> NabdhBatchFiveSettings.chooseVoiceSpeed(this));
        }"""),
    ("            nabdhFeatureRow(context, content, 501);", """            nabdhFeatureRow(context, content, 501);
            nabdhV1Button(context, content, R.string.NabdhMediaGuardian,
                    () -> NabdhBatchFiveSettings.showMediaGuardian(this));"""),
    ("""        super.onActivityResultFragment(requestCode, resultCode, data);""", """        super.onActivityResultFragment(requestCode, resultCode, data);
        if (featureId == 0 && titleRes == R.string.NabdhNetworkTitle
                && requestCode == NabdhBatchFiveSettings.SELECT_PHOTO) {
            if (!nabdhMediaSharePending && resultCode == android.app.Activity.RESULT_OK
                    && data != null && data.getData() != null && getParentActivity() != null) {
                nabdhMediaSharePending = true;
                NabdhBatchFiveSettings.shareSelectedPhoto(this, data.getData(),
                        () -> nabdhMediaSharePending = false);
            }
            return;
        }"""),
    ("    private boolean nabdhFileInspectionPending;", """    private boolean nabdhFileInspectionPending;
    private boolean nabdhMediaSharePending;"""),
    ("""        card.addView(gentleBoost);
        TextView note""", """        card.addView(gentleBoost);
        android.widget.Switch speech = new android.widget.Switch(context);
        speech.setText(nabdhText(context, R.string.NabdhSpeechClarity));
        speech.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        speech.setChecked(prefs.getBoolean("speech_clarity_enabled", false));
        speech.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean("speech_clarity_enabled", checked).apply());
        card.addView(speech);
        TextView note"""))

template = templates / "NabdhBatchFiveSettings.java"
(telegram / "ui" / template.name).write_bytes(template.read_bytes())
strings = {
    "NabdhSpeechClarity": ("Reduce low-frequency noise in voice playback", "تخفيف ضوضاء الترددات المنخفضة في الرسائل الصوتية"),
    "NabdhVoiceSpeed": ("Voice message speed", "سرعة الرسائل الصوتية"),
    "NabdhMediaGuardian": ("Media Guardian", "حماية الوسائط"),
    "NabdhMediaPickPhoto": ("Choose a JPEG to share", "اختيار صورة JPEG للمشاركة"),
    "NabdhMediaGuardianInfo": (
        "Share a separate JPEG copy with location and camera metadata removed. The share copy is resized to fit 2048 pixels per side. The original is unchanged and text in the pixels stays visible.",
        "شارك نسخة مستقلة من صورة JPEG بعد إزالة بيانات الموقع والكاميرا. تُصغّر نسخة المشاركة إلى 2048 بكسل كحد أقصى لكل ضلع. تبقى الصورة الأصلية كما هي ويظل النص داخل الصورة ظاهرًا."),
    "NabdhMediaCleanShare": ("Share cleaned photo", "مشاركة الصورة بعد التنظيف"),
    "NabdhMediaCleanFailure": ("Could not prepare a clean JPEG copy. Choose a valid JPEG up to 32 MiB.",
                               "تعذر تجهيز نسخة JPEG نظيفة. اختر صورة JPEG صالحة حتى 32 ميبيبايت."),
}
for index, locale in enumerate(("values", "values-ar")):
    rows = "\n".join(f'    <string name="{key}">{escape(value[index])}</string>'
                     for key, value in strings.items())
    (root / "res" / locale / "nabdh_roadmap_batch_five.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + rows + "\n</resources>\n",
        encoding="utf-8")
print("PASS: Batch 5 transfer scheduling, upload resume and media controls")
