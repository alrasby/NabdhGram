package net.nabdhserv.cardtest;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Exercises the selected Play welcome mode on a fresh offline install. */
public final class ReviewDemoProbe extends Instrumentation {
    private boolean demo = true;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        demo = !"false".equals(args.getString("demo"));
        start();
    }

    @Override public void onStart() {
        String stage = "launch app";
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            Class<?> launch = context.getClassLoader().loadClass("org.telegram.ui.LaunchActivity");
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(context.getPackageName(), launch.getName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            onMain(() -> {
                context.startActivity(intent);
                return null;
            });
            Field instance = launch.getField("instance");
            Field layoutField = launch.getField("actionBarLayout");
            await(() -> instance.get(null) != null && layoutField.get(instance.get(null)) != null);
            Object layout = onMain(() -> layoutField.get(instance.get(null)));
            await(() -> isScreen(top(layout), "IntroActivity"));

            if (!demo) {
                stage = "verify regular welcome and open Telegram sign-in";
                await(() -> find(root(layout), "Start with NabdhGram") != null);
                if (onMain(() -> find(root(layout), "Try demo") != null)) {
                    throw new AssertionError("Unexpected demo entry in the live Play build");
                }
                click(layout, "Start with NabdhGram");
                await(() -> isScreen(top(layout), "LoginActivity"));
                result.putString("stream", "\nPLAY_LIVE_PASS: regular welcome without demo opens Telegram sign-in\n");
                finish(Activity.RESULT_OK, result);
                return;
            }

            stage = "open Try demo from welcome";
            click(layout, "Try demo");
            await(() -> isScreen(top(layout), "NabdhReviewDemoActivity"));

            stage = "open sample chat and show its messages";
            click(layout, "Sample chat");
            await(() -> find(root(layout), "Please review the draft") != null);

            stage = "run Catch Me Up and show sample tasks";
            click(layout, "Catch Me Up");
            await(() -> find(root(layout), "Visible tasks:") != null
                    && find(root(layout), "We agreed to publish") != null);

            stage = "open File Guardian from the same demo screen";
            click(layout, "File Guardian");
            stage = "inspect bundled sample.zip";
            click(layout, "Inspect sample.zip");
            checkVerdict(layout, "matches the declared file type");
            stage = "inspect disguising sample.png";
            click(layout, "Inspect sample.png");
            checkVerdict(layout, "does not match its displayed extension");
            back(layout);

            stage = "return to normal sign-in without creating an account";
            await(() -> isScreen(top(layout), "IntroActivity"));
            Class<?> accounts = context.getClassLoader().loadClass("org.telegram.messenger.UserConfig");
            if ((int) accounts.getMethod("getActivatedAccountsCount").invoke(null) != 0) {
                throw new AssertionError("Demo changed account activation");
            }
            click(layout, "Start with NabdhGram");
            await(() -> isScreen(top(layout), "LoginActivity"));
            result.putString("stream", "\nPLAY_REVIEW_PASS: offline welcome entry, samples, recap, file verdicts and sign-in return\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", "\nPLAY_REVIEW_FAIL: " + stage + " (" + (error.getCause() == null ? error : error.getCause()) + ")\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void checkVerdict(Object layout, String message) throws Exception {
        onMain(() -> {
            TextView verdict = root(layout).findViewWithTag("nabdh-demo-file-verdict");
            String value = verdict == null ? "" : verdict.getText().toString();
            if (!value.contains(message)) {
                throw new AssertionError("Demo verdict was " + value.replace('\n', ' '));
            }
            return null;
        });
    }

    private void click(Object layout, String text) throws Exception {
        await(() -> {
            View candidate = find(root(layout), text);
            return candidate != null && candidate.isShown() && candidate.isClickable()
                    && !(boolean) layout.getClass().getMethod("checkTransitionAnimation").invoke(layout);
        });
        onMain(() -> {
            View view = find(root(layout), text);
            if (view == null || !view.isShown() || !view.performClick()) {
                throw new AssertionError("Action is unavailable: " + text);
            }
            return null;
        });
    }

    private void back(Object layout) throws Exception {
        onMain(() -> {
            Object fragment = top(layout);
            fragment.getClass().getMethod("finishFragment").invoke(fragment);
            return null;
        });
        SystemClock.sleep(450);
    }

    private static View root(Object layout) throws Exception {
        Object fragment = top(layout);
        return fragment == null ? null : (View) fragment.getClass().getMethod("getFragmentView").invoke(fragment);
    }

    private static View find(View view, String text) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(text)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private <T> T onMain(Callable<T> operation) throws Exception {
        FutureTask<T> task = new FutureTask<>(operation);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    private void await(Callable<Boolean> condition) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 20000;
        do {
            if (onMain(condition)) return;
            SystemClock.sleep(200);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Timed out");
    }

    private static Object top(Object layout) throws Exception {
        return layout.getClass().getMethod("getLastFragment").invoke(layout);
    }

    private static boolean isScreen(Object fragment, String name) {
        return fragment != null && fragment.getClass().getSimpleName().equals(name);
    }
}
