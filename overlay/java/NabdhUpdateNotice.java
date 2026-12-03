package org.telegram.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/** Foreground-only notices from the official public channel for direct APK distributions. */
public final class NabdhUpdateNotice {
    private static final long FRESH = 5L * 60 * 1000;
    private static final long RETRY = 60L * 1000;
    private static final long FOREGROUND_CHECK = 15L * 1000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "NabdhUpdateCheck");
        t.setDaemon(true);
        return t;
    });
    // Accessed only from the UI thread.
    private static boolean busy;
    private static long retryAfter;
    private static WeakReference<BaseFragment> foreground = new WeakReference<>(null);
    private static WeakReference<BaseFragment> manualTarget = new WeakReference<>(null);
    private static final Runnable POLL = new Runnable() {
        @Override public void run() {
            BaseFragment fragment = foreground.get();
            if (fragment == null || fragment.isPaused()) return;
            check(fragment, false);
            MAIN.postDelayed(this, FOREGROUND_CHECK);
        }
    };
    private static NabdhUpdatePolicy.Release cached;
    private static long cachedAt = -1;
    private NabdhUpdateNotice() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences("nabdh_update_notice", Context.MODE_PRIVATE);
    }
    // The project strips this manifest permission from the Play AAB.
    // Fail closed if package info cannot be obtained.
    public static boolean directDistribution(Context context) {
        if (context == null) return false;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(
                context.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) for (String p : info.requestedPermissions) {
                if (android.Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(p)) return true;
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
        return false;
    }
    private static int installed(Context context) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
    }
    private static String str(Context c, int id) { return NabdhStrings.get(c, id); }
    private static Activity activity(BaseFragment fragment) {
        Activity a = fragment == null ? null : fragment.getParentActivity();
        return a != null && !a.isFinishing() && !a.isDestroyed() ? a : null;
    }
    public static void resume(BaseFragment fragment) {
        if (!directDistribution(activity(fragment))) return;
        foreground = new WeakReference<>(fragment);
        MAIN.removeCallbacks(POLL);
        MAIN.post(POLL);
    }
    public static void pause(BaseFragment fragment) {
        if (foreground.get() == fragment) {
            foreground.clear();
            MAIN.removeCallbacks(POLL);
        }
        if (manualTarget.get() == fragment) manualTarget.clear();
    }
    public static void settings(BaseFragment fragment) {
        Activity a = activity(fragment);
        if (!directDistribution(a)) return;
        boolean enabled = prefs(a).getBoolean("enabled", true);
        fragment.showDialog(new AlertDialog.Builder(a)
            .setTitle(str(a, R.string.NabdhUpdateAuto))
            .setMessage(str(a, enabled ? R.string.NabdhUpdateAutoEnabled : R.string.NabdhUpdateAutoDisabled))
            .setPositiveButton(str(a, enabled ? R.string.NabdhUpdateDisable : R.string.NabdhUpdateEnable),
                (d, w) -> prefs(a).edit().putBoolean("enabled", !enabled).apply())
            .setNegativeButton(str(a, R.string.NabdhUpdateClose), null).create());
    }
    public static void check(BaseFragment fragment, boolean manual) {
        Activity a = activity(fragment);
        if (a == null || fragment.isPaused() || !a.hasWindowFocus() || !directDistribution(a)) return;
        if (!manual && !prefs(a).getBoolean("enabled", true)) return;
        long now = SystemClock.elapsedRealtime();
        if (!manual && cached != null && now - cachedAt < FRESH) {
            display(fragment, cached, false);
            return;
        }
        if (!manual && now < retryAfter) return;
        if (manual) manualTarget = new WeakReference<>(fragment);
        if (busy) return;
        busy = true;
        retryAfter = now + RETRY;
        IO.execute(() -> {
            NabdhUpdatePolicy.Release release = null;
            try { release = fetch(); } catch (Exception ignored) {}
            final NabdhUpdatePolicy.Release result = release;
            MAIN.post(() -> {
                busy = false;
                BaseFragment requested = manualTarget.get();
                manualTarget.clear();
                BaseFragment current = requested == null ? foreground.get() : requested;
                if (result != null) {
                    cached = result;
                    cachedAt = SystemClock.elapsedRealtime();
                    display(current, result, requested != null);
                } else if (requested != null) {
                    message(current, R.string.NabdhUpdateError);
                }
            });
        });
    }
    private static NabdhUpdatePolicy.Release fetch() throws Exception {
        HttpsURLConnection conn = (HttpsURLConnection) new URL(NabdhUpdatePolicy.CHANNEL_FEED).openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "text/html");
            conn.setRequestProperty("Accept-Encoding", "identity");
            if (conn.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            if (conn.getContentLength() > NabdhUpdatePolicy.MAX_CHANNEL_BYTES)
                throw new IllegalStateException("size");
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int count;
                long deadline = SystemClock.elapsedRealtime() + 10000;
                while ((count = in.read(buf)) != -1) {
                    if (out.size() + count > NabdhUpdatePolicy.MAX_CHANNEL_BYTES ||
                            SystemClock.elapsedRealtime() > deadline) throw new IllegalStateException("limit");
                    out.write(buf, 0, count);
                }
                return NabdhUpdatePolicy.parseChannel(StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(out.toByteArray())).toString());
            }
        } finally { conn.disconnect(); }
    }
    private static void message(BaseFragment fragment, int id) {
        Activity a = activity(fragment);
        if (a == null || fragment.isPaused() || !a.hasWindowFocus()) return;
        fragment.showDialog(new AlertDialog.Builder(a)
            .setTitle(str(a, R.string.NabdhUpdateTitle))
            .setMessage(str(a, id))
            .setPositiveButton(str(a, R.string.NabdhUpdateClose), null).create());
    }
    private static void display(BaseFragment fragment, NabdhUpdatePolicy.Release release, boolean manual) {
        Activity a = activity(fragment);
        if (a == null || fragment.isPaused() || !a.hasWindowFocus()) return;
        SharedPreferences p = prefs(a);
        if (!manual && !p.getBoolean("enabled", true)) return;
        try {
            if (!release.newerThan(installed(a))) {
                if (manual) message(fragment, release.code == 0 ?
                    R.string.NabdhUpdateNoAnnouncement : R.string.NabdhUpdateCurrent);
                return;
            }
        } catch (PackageManager.NameNotFoundException e) {
            if (manual) message(fragment, R.string.NabdhUpdateError);
            return;
        }
        if (!manual && p.getInt("shown", 0) >= release.code) return;
        Locale selected = org.telegram.messenger.LocaleController.getInstance().getCurrentLocale();
        List<String> notes = release.notes(selected != null && "ar".equals(selected.getLanguage()));
        StringBuilder body = new StringBuilder(String.format(Locale.ROOT,
                str(a, R.string.NabdhUpdateAvailable), release.label));
        body.append("\n\n").append(str(a, R.string.NabdhUpdateWhatsNew));
        if (notes.isEmpty()) {
            body.append("\n").append(str(a, R.string.NabdhUpdateNotesUnavailable));
        } else {
            for (String note : notes) body.append("\n• ").append(note);
        }
        Dialog dialog = new AlertDialog.Builder(a)
            .setTitle(str(a, R.string.NabdhUpdateTitle))
            .setMessage(body.toString())
            .setPositiveButton(str(a, R.string.NabdhUpdateChannel),
                (d, w) -> Browser.openUrl(a, NabdhUpdatePolicy.CHANNEL + "/" + release.postId))
            .setNegativeButton(str(a, R.string.NabdhUpdateClose), null).create();
        dialog.setOnShowListener(d -> p.edit().putInt("shown",
                Math.max(p.getInt("shown", 0), release.code)).apply());
        fragment.showDialog(dialog);
    }
}
