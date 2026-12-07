package net.nabdhserv.cardtest;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Uses the native login screen and real Test DCs on a clean Play-flavor test install. */
public final class ReviewLoginProbe extends Instrumentation {
    private Bundle arguments;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        arguments = args;
        start();
    }

    @Override public void onStart() {
        String stage = "validate test fixture";
        Bundle result = new Bundle();
        try {
            String phone = arguments.getString("phone", "");
            if (!phone.matches("99966[1-3][0-9]{4}")) throw new AssertionError("Expected a reserved test number");
            String digit = phone.substring(5, 6);
            String code = digit + digit + digit + digit + digit;
            boolean provision = "true".equals(arguments.getString("provision"));
            Context context = getTargetContext();
            Bundle metadata = context.getPackageManager().getApplicationInfo(
                    context.getPackageName(), PackageManager.GET_META_DATA).metaData;
            if (metadata == null || !metadata.getBoolean("net.nabdhserv.nabdhgram.PLAY_REVIEW")) {
                throw new AssertionError("Missing review marker on installed Play flavor");
            }

            stage = "open visible review option from a clean install";
            progress(stage);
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
            await("main activity layout", 25000, () -> {
                Object activity = instance.get(null);
                return activity != null && layoutField.get(activity) != null;
            });
            Object layout = onMain(() -> layoutField.get(instance.get(null)));
            await("welcome screen", 12000, () -> isScreen(top(layout), "IntroActivity"));
            onMain(() -> {
                View start = (View) field(top(layout), "startMessagingButton");
                if (!start.isShown() || !start.performClick()) throw new AssertionError("Welcome action is unavailable");
                return null;
            });
            await("native login screen", 12000, () -> isScreen(top(layout), "LoginActivity"));
            Object login = onMain(() -> top(layout));
            Object phoneView = onMain(() -> currentSlide(login));
            Object connections = login.getClass().getMethod("getConnectionsManager").invoke(login);
            onMain(() -> {
                if (isTestDc(connections)) throw new AssertionError("Test DC was selected without user input");
                View toggle = (View) field(phoneView, "testBackendCheckBox");
                if (toggle == null || !toggle.isShown() || !toggle.performClick()) {
                    throw new AssertionError("Play review option is unavailable");
                }
                return null;
            });
            await("test DC selected and phone prefix filled", 9000, () ->
                    isTestDc(connections) && "999".contentEquals(((TextView) field(phoneView, "codeField")).getText()));
            onMain(() -> {
                Object dialog = login.getClass().getMethod("getVisibleDialog").invoke(login);
                if (dialog instanceof android.app.Dialog) ((android.app.Dialog) dialog).dismiss();
                ((TextView) field(phoneView, "phoneField")).setText(phone.substring(3));
                next(phoneView, null);
                return null;
            });

            stage = "receive Telegram test code prompt";
            progress(stage);
            await("code prompt", 46000, () -> {
                int page = (int) field(login, "currentViewNum");
                return (page == 1 || page == 2)
                        && !((boolean) field(field(currentSlide(login), "codeFieldContainer"), "isFocusSuppressed"));
            });
            Object codeSlide = onMain(() -> currentSlide(login));
            onMain(() -> {
                Object entry = field(codeSlide, "codeFieldContainer");
                Object[] fields = (Object[]) field(entry, "codeField");
                if (fields.length != code.length()) throw new AssertionError("Unexpected test code length");
                next(codeSlide, code);
                return null;
            });

            stage = "use reusable test code on the native login screen";
            progress(stage);
            Object config = login.getClass().getMethod("getUserConfig").invoke(login);
            try {
                await("authorized test account or registration", 46000, () -> {
                    if (isActivated(config) || (int) field(login, "currentViewNum") == 5) return true;
                    if (field(codeSlide, "lastError") instanceof String) {
                        String reply = (String) field(codeSlide, "lastError");
                        if (!reply.isEmpty()) throw new AssertionError("Telegram rejected the test login");
                    }
                    return false;
                });
            } catch (Throwable error) {
                progress(onMain(() -> {
                    Object reply = field(codeSlide, "lastError");
                    String name = reply instanceof String ? (String) reply : "";
                    if (!name.matches("[A-Z_]{3,64}")) name = "none or non-standard";
                    return "authorization diagnostic: reply=" + name
                            + ", page=" + field(login, "currentViewNum")
                            + ", pending=" + field(codeSlide, "nextPressed");
                }));
                throw error;
            }
            if (!onMain(() -> isActivated(config))) {
                if (!provision) throw new AssertionError("The reviewer would be asked to register");
                stage = "provision disposable sandbox account";
                progress(stage);
                onMain(() -> {
                    Object registration = currentSlide(login);
                    ((TextView) field(registration, "firstNameField")).setText("NabdhGram Review");
                    next(registration, null);
                    return null;
                });
                await("authorized sandbox fixture", 46000, () -> isActivated(config));
            }

            stage = "open Saved Messages on the authorized test account";
            progress(stage);
            await("chat list", 22000, () -> isScreen(top(layout), "MainTabsActivity")
                    || isScreen(top(layout), "DialogsActivity"));
            onMain(() -> {
                if (!isTestDc(connections) || (boolean) config.getClass().getField("syncContacts").get(config)) {
                    throw new AssertionError("Review login was not isolated");
                }
                long owner = (long) config.getClass().getMethod("getClientUserId").invoke(config);
                ClassLoader loader = context.getClassLoader();
                Class<?> chatType = loader.loadClass("org.telegram.ui.ChatActivity");
                Object chat = chatType.getMethod("of", long.class).invoke(null, owner);
                Object fragment = top(layout);
                Class<?> base = loader.loadClass("org.telegram.ui.ActionBar.BaseFragment");
                if (!(boolean) base.getMethod("presentFragment", base).invoke(fragment, chat)) {
                    throw new AssertionError("Could not open Saved Messages");
                }
                return null;
            });
            await("Saved Messages view", 12000, () -> isScreen(top(layout), "ChatActivity"));
            result.putString("stream", "\nPLAY_REVIEW_PASS: " + (provision ? "fixture ready" : "fresh install login and chat") + "\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            // Keep test credentials and Telegram responses out of the CI log.
            Throwable cause = error.getCause() == null ? error : error.getCause();
            result.putString("stream", "\nPLAY_REVIEW_FAIL: " + stage + " (" + cause.getClass().getSimpleName() + ")\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void progress(String stage) {
        Bundle status = new Bundle();
        status.putString("stream", "\nPLAY_REVIEW_STAGE: " + stage + "\n");
        sendStatus(0, status);
    }

    private <T> T onMain(Callable<T> operation) throws Exception {
        FutureTask<T> task = new FutureTask<>(operation);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    private void await(String operation, long timeout, Callable<Boolean> condition) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + timeout;
        do {
            if (onMain(condition)) return;
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Timed out waiting for " + operation);
    }

    private static Object top(Object layout) throws Exception {
        return layout.getClass().getMethod("getLastFragment").invoke(layout);
    }

    private static boolean isScreen(Object fragment, String className) {
        return fragment != null && fragment.getClass().getSimpleName().equals(className);
    }

    private static Object currentSlide(Object login) throws Exception {
        return ((Object[]) field(login, "views"))[(int) field(login, "currentViewNum")];
    }

    private static void next(Object slide, String code) throws Exception {
        slide.getClass().getMethod("onNextPressed", String.class).invoke(slide, code);
    }

    private static boolean isTestDc(Object connections) throws Exception {
        return (boolean) connections.getClass().getMethod("isTestBackend").invoke(connections);
    }

    private static boolean isActivated(Object config) throws Exception {
        return (boolean) config.getClass().getMethod("isClientActivated").invoke(config);
    }

    private static Object field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException inherited) {
                // Some native widgets extend their base class anonymously.
            }
        }
        throw new NoSuchFieldException(name);
    }
}
