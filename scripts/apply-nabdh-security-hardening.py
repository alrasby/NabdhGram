#!/usr/bin/env python3
"""Minimal security hardening for pinned Telegram 13.5.0 / NabdhGram.

Does not intercept messages, contacts, WebView traffic or Telegram VoIP.
Protects internal services and media notification PendingIntents; removes
a manifest-only legacy permission and bounds music metadata callbacks.
"""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-security-hardening.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]).resolve()

def once(source, old, new, reason):
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"FAIL security {reason}: expected one pinned anchor, got {count}")
    return source.replace(old, new, 1)

build = root / "TMessagesProj/build.gradle"
gradle = build.read_text(encoding="utf-8")
gradle = once(gradle, "com.google.guava:guava:31.1-android", "com.google.guava:guava:33.7.2-android",
    "apply fixed Android Guava release")
build.write_text(gradle, encoding="utf-8")

dictation = root / "TMessagesProj/jni/tinyasr_jni.c"
source = dictation.read_text(encoding="utf-8")
source = once(source,
    '"fopen %s failed (errno %d)", path, err[1]',
    '"Could not open Opus audio (errno %d)", err[1]',
    "omit audio path from file-open errors")
source = once(source,
    '"op_open_memory %s (%ld B): %d (errno %d)", path, file_len, err[0], err[1]',
    '"Could not decode Opus audio: %d (errno %d)", err[0], err[1]',
    "omit audio path from decoder errors")
dictation.write_text(source, encoding="utf-8")

# Recent Android Guava no longer brings jsr305 onto the Java classpath.
# These native annotations express the same nullable contract via AndroidX.
java = root / "TMessagesProj/src/main/java/org/telegram"
for relative in ("ui/web/WebInstantView.java", "messenger/voip/GroupCallMessage.java",
                 "messenger/MusicBrowserService.java"):
    path = java / relative
    source = once(path.read_text(encoding="utf-8"), "import javax.annotation.Nullable;",
                  "import androidx.annotation.Nullable;", "replace transitive nullable annotation")
    path.write_text(source, encoding="utf-8")

manifest = root / "TMessagesProj/src/main/AndroidManifest.xml"
m = manifest.read_text(encoding="utf-8")
# READ_CLIPBOARD has no Android runtime grant path for ordinary clipboard reads.
# It is present only in upstream's manifest and is not referenced in its Java code.
m = once(m, '    <uses-permission android:name="android.permission.READ_CLIPBOARD"/>\n',
         '', "legacy READ_CLIPBOARD")
m = once(m, '    <uses-permission android:name="android.permission.READ_PROFILE"/>\n',
         '', "obsolete READ_PROFILE")
# Old Android storage support must remain functional; do not grant broad storage
# beyond OS versions where the legacy permissions are meaningful.
m = once(m, '<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE"/>',
         '<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32"/>',
         "legacy read storage scope")
m = once(m, '<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" tools:node="replace" />',
         '<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="29" tools:node="replace" />',
         "legacy write storage scope")
# Android 8+ uses ShortcutManager instead of legacy shortcut broadcasts.
for name in ("android.permission.INSTALL_SHORTCUT",
             "com.android.launcher.permission.INSTALL_SHORTCUT",
             "com.android.launcher.permission.UNINSTALL_SHORTCUT"):
    declaration = f'<uses-permission android:name="{name}"'
    m = once(m, declaration, declaration + ' android:maxSdkVersion="25"',
             "legacy shortcut permission scope: " + name)
# The SMS Retriever broadcast is exported for Google Play Services, but
# only an authenticated sender holding Google's signature permission may
# provide an OTP. This is a RECEIVER permission, not a new app permission.
# Telegram 13.5 already enforces this permission. Fail if it regresses.
sms_receiver = (
         'android:name=".SmsReceiver"\n            android:exported="true"\n'
         '            android:permission="com.google.android.gms.auth.api.phone.permission.SEND">')
if m.count(sms_receiver) != 1:
    raise SystemExit("FAIL security Google Play Services SMS Retriever sender authentication")
# Only internal, explicitly started Telegram services with NO intent-filters.
# Account/contacts sync, telecom, browser browsing and FCM remain exported.
internal_services = (
    '.BringAppForegroundService', '.NotificationsService', '.VideoEncodingService',
    'org.telegram.ui.Stories.recorder.StoryUploadingService', '.ImportingService',
    '.LocationSharingService', '.MusicPlayerService'
)
for name in internal_services:
    tag = f'android:name="{name}"'
    start = m.find('<service', 0)
    matches = []
    while start >= 0:
        end = m.find('/>', start)
        end2 = m.find('</service>', start)
        if end2 != -1 and (end == -1 or end2 < end):
            end = end2 + len('</service>') - 2
        if end == -1: break
        block = m[start:end + 2]
        if tag in block:
            matches.append((start, end + 2, block))
        start = m.find('<service', end + 2)
    if len(matches) != 1:
        raise SystemExit(f"FAIL security {name}: cannot isolate unique service")
    start, end, block = matches[0]
    if 'android:exported="true"' not in block or '<intent-filter' in block:
        raise SystemExit(f"FAIL security {name}: service exposure changed upstream")
    m = m[:start] + block.replace('android:exported="true"',
                                  'android:exported="false"', 1) + m[end:]
manifest.write_text(m, encoding="utf-8")

player = root / "TMessagesProj/src/main/java/org/telegram/messenger/MusicPlayerService.java"
s = player.read_text(encoding="utf-8")
s = once(s, '    private String loadingFilePath;',
'''    private String loadingFilePath;

    // Prevent legacy RemoteControlClient polling callbacks from retaining a
    // destroyed Service, and cap duration polling when metadata never arrives.
    private Runnable nabdhMetadataUpdate;
    private int nabdhMetadataRetries;
    private volatile boolean nabdhDestroyed;
'''.rstrip(), "music pending callback fields")
s = once(s, '                AndroidUtilities.runOnUIThread(new Runnable() {',
'''                if (nabdhMetadataUpdate != null) {
                    AndroidUtilities.cancelRunOnUIThread(nabdhMetadataUpdate);
                }
                nabdhMetadataRetries = 0;
                nabdhMetadataUpdate = new Runnable() {''',
"music callback replace")
s = once(s,
'''                        if (remoteControlClient == null || MediaController.getInstance().getPlayingMessageObject() == null) {
                            return;
                        }
                        if (MediaController.getInstance().getPlayingMessageObject().audioPlayerDuration == C.TIME_UNSET) {
                            AndroidUtilities.runOnUIThread(this, 500);
                            return;
                        }''',
'''                        if (nabdhDestroyed || remoteControlClient == null ||
                                MediaController.getInstance().getPlayingMessageObject() == null) {
                            nabdhMetadataUpdate = null;
                            return;
                        }
                        if (MediaController.getInstance().getPlayingMessageObject().audioPlayerDuration == C.TIME_UNSET) {
                            // Do not poll forever in the background on a broken
                            // stream or an audio item that never resolves duration.
                            if (++nabdhMetadataRetries <= 12) {
                                AndroidUtilities.runOnUIThread(this, 500);
                            } else {
                                nabdhMetadataUpdate = null;
                            }
                            return;
                        }
                        nabdhMetadataUpdate = null;''',
"bounded duration retry")
s = once(s,
'''                }, 1000);
            }
            if (MediaController.getInstance().isDownloadingCurrentMessage()) {''',
'''                };
                AndroidUtilities.runOnUIThread(nabdhMetadataUpdate, 1000);
            }
            if (MediaController.getInstance().isDownloadingCurrentMessage()) {''',
"media callback schedule")
s = once(s,
'''    public void onDestroy() {
        unregisterReceiver(headsetPlugReceiver);''',
'''    public void onDestroy() {
        nabdhDestroyed = true;
        if (nabdhMetadataUpdate != null) {
            AndroidUtilities.cancelRunOnUIThread(nabdhMetadataUpdate);
            nabdhMetadataUpdate = null;
        }
        unregisterReceiver(headsetPlugReceiver);''',
"service cleanup")
s = once(s,
    "            audioManager.unregisterRemoteControlClient(remoteControlClient);",
    """            audioManager.unregisterRemoteControlClient(remoteControlClient);
            try {
                audioManager.unregisterMediaButtonEventReceiver(
                        new ComponentName(getApplicationContext(), MusicPlayerReceiver.class.getName()));
            } catch (RuntimeException ignored) {
                // Some OEM audio services unregister the receiver internally.
            }
            remoteControlClient = null;""",
    "release legacy remote controls")
s = once(s,
    "            mediaSession.setActive(false);\n        }",
    """            mediaSession.setActive(false);
        }
        if (imageReceiver != null) {
            imageReceiver.setImageBitmap((BitmapDrawable) null);
            imageReceiver = null;
        }
        if (albumArtPlaceholder != null) {
            albumArtPlaceholder.recycle();
            albumArtPlaceholder = null;
        }""",
    "clear service-owned artwork while retaining Telegram's shared media session")
# Media-button PendingIntent remains MUTABLE, because Android fills key events.
# Action buttons and artwork notifications need no fill-in and must be immutable.
button_actions = ("NOTIFY_PREVIOUS", "NOTIFY_CLOSE", "NOTIFY_PAUSE",
                  "NOTIFY_NEXT", "NOTIFY_PLAY")
for action in button_actions:
    before = 'new Intent(' + action + '), fixIntentFlags(PendingIntent.FLAG_MUTABLE'
    after = ('new Intent(' + action +
             ').setClass(this, MusicPlayerReceiver.class), fixIntentFlags(PendingIntent.FLAG_IMMUTABLE')
    s = once(s, before, after, "implicit legacy notification " + action)
# The modern MediaStyle notifications are already explicit, but their action
# fields are immutable as well; no inline reply or mutable parameters needed.
s = s.replace('fixIntentFlags(PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_CANCEL_CURRENT)',
              'fixIntentFlags(PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT)')
s = once(s,
'''PendingIntent contentIntent = PendingIntent.getActivity(ApplicationLoader.applicationContext, 0, intent, fixIntentFlags(PendingIntent.FLAG_MUTABLE));''',
'''PendingIntent contentIntent = PendingIntent.getActivity(ApplicationLoader.applicationContext, 0, intent, fixIntentFlags(PendingIntent.FLAG_IMMUTABLE));''',
"player notification content intent")
player.write_text(s, encoding="utf-8")

# Telegram 13.2.2 retains the most recently created LaunchActivity through
# two static strong references. The OS can destroy/recreate that Activity
# during a rotation or a resource configuration change. Clearing references
# to the destroyed instance prevents retaining its entire old view hierarchy.
# The identity checks are essential: NEVER clear a newer live Activity.
launch = root / "TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java"
launch_source = launch.read_text(encoding="utf-8")
launch_source = once(launch_source,
'''        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && frameMetricsOverlayView != null) {
            frameMetricsOverlayView.detach();
        }
    }

    private static void onDestroyStaticResources()''',
'''        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && frameMetricsOverlayView != null) {
            frameMetricsOverlayView.detach();
        }
        if (instance == this) {
            instance = null;
        }
        if (staticInstanceForAlerts == this) {
            staticInstanceForAlerts = null;
        }
    }

    private static void onDestroyStaticResources()''',
"LaunchActivity static stale references")
launch_source = once(launch_source,
    "    private static LaunchActivity staticInstanceForAlerts;",
    "    private Runnable nabdhFreeSpaceCheck;\n    private static LaunchActivity staticInstanceForAlerts;",
    "track pending disk-space work")
launch_source = once(launch_source,
'''        Utilities.globalQueue.postRunnable(() -> {
            if (!UserConfig.getInstance(currentAccount).isClientActivated()) {''',
'''        if (nabdhFreeSpaceCheck != null) {
            Utilities.globalQueue.cancelRunnable(nabdhFreeSpaceCheck);
        }
        nabdhFreeSpaceCheck = () -> {
            if (!UserConfig.getInstance(currentAccount).isClientActivated()) {''',
    "coalesce disk-space work")
launch_source = once(launch_source,
'''        }, 2000);
    }
    public static void checkFreeDiscSpaceStatic''',
'''        };
        Utilities.globalQueue.postRunnable(nabdhFreeSpaceCheck, 2000);
    }
    public static void checkFreeDiscSpaceStatic''',
    "schedule cancellable disk-space work")
launch_source = once(launch_source,
'''                            if (checkFreeDiscSpaceShown) {
                                return;
                            }''',
'''                            if (isFinishing() || isDestroyed() || checkFreeDiscSpaceShown) {
                                return;
                            }''',
    "guard disk-space dialog after Activity teardown")
launch_source = once(launch_source,
'''        if (staticInstanceForAlerts == this) {
            staticInstanceForAlerts = null;
        }''',
'''        if (staticInstanceForAlerts == this) {
            staticInstanceForAlerts = null;
        }
        if (nabdhFreeSpaceCheck != null) {
            Utilities.globalQueue.cancelRunnable(nabdhFreeSpaceCheck);
            nabdhFreeSpaceCheck = null;
        }''',
    "cancel pending disk-space work on Activity teardown")
launch.write_text(launch_source, encoding="utf-8")

browser = root / "TMessagesProj/src/main/java/org/telegram/messenger/MusicBrowserService.java"
source = browser.read_text(encoding="utf-8")
source = once(source,
    "            stopSelf();\n            result.detach();\n            return;",
    "            result.sendResult(java.util.Collections.emptyList());\n            stopSelf();\n            return;",
    "complete media browse requests if the app locks after client authorization")
browser.write_text(source, encoding="utf-8")

sound = browser.parent / "voip/CallNotificationSoundProvider.java"
source = once(sound.read_text(encoding="utf-8"),
    "\t\tif (!\"r\".equals(mode)) {",
    '''		final int callerUid = android.os.Binder.getCallingUid();
		if (callerUid != android.os.Process.myUid()
				&& callerUid != android.os.Process.SYSTEM_UID
				&& (getContext() == null || getContext().getPackageManager().checkSignatures(
						callerUid, android.os.Process.SYSTEM_UID)
						!= android.content.pm.PackageManager.SIGNATURE_MATCH)) {
			throw new SecurityException("Call audio is limited to the Android notification system");
		}
		if (!"r".equals(mode)) {''',
    "restrict the call-sound provider before it can trigger ringtone or vibration")
sound.write_text(source, encoding="utf-8")

cast = browser.parent / "chromecast/ChromecastFileServer.java"
source = cast.read_text(encoding="utf-8")
source = once(source, '    private static final String TAG = "CAST_SERVER";\n',
    '''    private static final int NABDH_MAX_CAST_CLIENTS = 16;
    private static final int NABDH_MAX_PLAYLIST_BYTES = 1024 * 1024;
    private static volatile String nabdhCastPrefix = "/cast/" + java.util.UUID.randomUUID();
''', "local Cast access scope")
source = once(source, "        super(PORT);", '''        super(PORT);
        setAsyncRunner(new DefaultAsyncRunner() {
            @Override public synchronized void exec(ClientHandler client) {
                if (getRunning().size() >= NABDH_MAX_CAST_CLIENTS) {
                    client.close();
                    return;
                }
                super.exec(client);
            }
        });''', "local Cast connection limit")
source = once(source, "    private final HashMap<String, ChromecastMedia> castedFiles = new HashMap<>();\n    private Pair<String, File> coverFile = null;",
    "    private final Map<String, ChromecastMedia> castedFiles = new java.util.concurrent.ConcurrentHashMap<>();\n    private volatile Pair<String, File> coverFile = null;",
    "publish media registration safely to request threads")
source = once(source, "                stop();\n                started = false;",
    '                stop();\n                nabdhCastPrefix = "/cast/" + java.util.UUID.randomUUID();\n                started = false;',
    "expire the Cast capability when playback stops")
start = source.index("    private final AtomicInteger reqId")
end = source.index("        final ChromecastMedia mediaFile = getFile(path);", start)
source = source[:start] + '''    @Override
    public Response serve(IHTTPSession session) {
        try {
            return addCorsHeaders(serveImpl(session));
        } catch (IllegalArgumentException invalid) {
            return addCorsHeaders(newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "invalid request"));
        } catch (Exception error) {
            return addCorsHeaders(newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "error reading file"));
        }
    }

    private Response serveImpl(IHTTPSession session) throws Exception {
        final String requested = session.getUri();
        final String prefix = nabdhCastPrefix;
        if (requested == null || !requested.startsWith(prefix + "/")) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "file not found");
        }
        switch (session.getMethod()) {
            case OPTIONS:
                return newFixedLengthResponse(Response.Status.OK, "text/plain", "");
            case GET:
            case HEAD:
                break;
            default:
                return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, "text/plain", "method not allowed");
        }
        final String path = requested.substring(prefix.length());
        if ("/".equals(path)) {
            return serveAvailableRoutes(getHost());
        }
''' + source[end:]
source = once(source,
    "        final File file = coverFile != null && coverFile.first.equalsIgnoreCase(path) ? coverFile.second : null;",
    "        final Pair<String, File> cover = coverFile;\n        final File file = cover != null && cover.first.equals(path) ? cover.second : null;",
    "read cover state once")
start = source.index("    private Response serveAvailableRoutes(")
end = source.index("    private Response serveFileImpl (IHTTPSession session, ChromecastMedia", start)
source = source[:start] + '''    private Response serveAvailableRoutes(String host) {
        // A receiver gets its selected media URL from the Cast controller.
        return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "file not found");
    }

''' + source[end:]
source = once(source, '''        final Map<String, String> headers = session.getHeaders();
        final String host = headers.get("host");''', '''        final String host = getHost();''', "trusted address for Cast playlists")
source = once(source, "            final byte[] bytes = Base64.decode(base64, Base64.DEFAULT);",
    '''            if (base64.length() > ((NABDH_MAX_PLAYLIST_BYTES + 2) / 3) * 4)
                throw new IllegalArgumentException("playlist too large");
            final byte[] bytes = Base64.decode(base64, Base64.DEFAULT);''', "limit inline Cast playlist allocation")
source = once(source, "        final long fileSize = source.open(dataSpecBuilder.build());\n        source.close();",
    '''        final long fileSize;
        try {
            fileSize = source.open(dataSpecBuilder.build());
        } finally {
            source.close();
        }''', "close Cast data sources on failed opens")
source = once(source, '''            final byte[] readBuffer = new byte[(int) readSize];
            source.open(dataSpecBuilder.build());
            source.read(readBuffer, 0, (int) readSize);
            source.close();

            return newFixedLengthResponse(Response.Status.OK, file.mimeType, fixHlsManifest(new String(readBuffer), host));''',
    '''            final java.io.ByteArrayOutputStream playlist = new java.io.ByteArrayOutputStream();
            try (InputStream input = new DataSourceInputStream(source, dataSpecBuilder.build())) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (playlist.size() + count > NABDH_MAX_PLAYLIST_BYTES)
                        throw new IllegalArgumentException("playlist too large");
                    playlist.write(buffer, 0, count);
                }
            }
            return newFixedLengthResponse(Response.Status.OK, file.mimeType,
                    fixHlsManifest(new String(playlist.toByteArray(), java.nio.charset.StandardCharsets.UTF_8), host));''',
    "bounded Cast playlist reads with guaranteed close")
source = once(source, '        return "http://" + host + path;',
    '        return "http://" + host + nabdhCastPrefix + path;', "include the local capability in receiver URLs")
for import_line in ("import android.util.Log;", "import com.google.android.gms.cast.MediaMetadata;", "import java.util.concurrent.atomic.AtomicInteger;"):
    source = once(source, import_line + "\n", "", "remove unused Cast enumeration/logging import")
cast.write_text(source, encoding="utf-8")
print("PASS: internal services, MediaPlayer lifecycle, LaunchActivity refs, PendingIntents and legacy storage scope")
