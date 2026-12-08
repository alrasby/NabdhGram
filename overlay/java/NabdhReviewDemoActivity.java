package org.telegram.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.NabdhFileGuard;
import org.telegram.ui.Components.NabdhV1Engine;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/** Local, read-only samples. No account, Telegram controllers, or network access. */
public final class NabdhReviewDemoActivity extends BaseFragment {
    private static final String META_DATA = "net.nabdhserv.nabdhgram.PLAY_REVIEW";
    private enum Page { HOME, CHAT, RECAP, FILES }

    private final Page page;

    public NabdhReviewDemoActivity() {
        this(Page.HOME);
    }

    private NabdhReviewDemoActivity(Page page) {
        this.page = page;
    }

    public static boolean isAvailable(Context context) {
        try {
            Bundle metadata = context.getPackageManager().getApplicationInfo(
                    context.getPackageName(), PackageManager.GET_META_DATA).metaData;
            return metadata != null && metadata.getBoolean(META_DATA);
        } catch (PackageManager.NameNotFoundException unavailable) {
            return false;
        }
    }

    @Override
    public boolean onFragmentCreate() {
        return isAvailable(org.telegram.messenger.ApplicationLoader.applicationContext)
                && super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(NabdhStrings.get(context, R.string.NabdhDemoTitle));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(24));
        content.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        fragmentView = scroll;

        label(context, content, NabdhStrings.get(context, R.string.NabdhDemoScope), 15);
        switch (page) {
            case HOME:
                button(context, content, R.string.NabdhDemoChat, () -> show(Page.CHAT));
                button(context, content, R.string.NabdhDemoRecap, () -> show(Page.RECAP));
                button(context, content, R.string.NabdhDemoFiles, () -> show(Page.FILES));
                break;
            case CHAT:
                label(context, content, NabdhStrings.get(context, R.string.NabdhDemoChat), 23);
                label(context, content, NabdhStrings.get(context, R.string.NabdhDemoMessages), 17);
                button(context, content, R.string.NabdhDemoRecap, () -> show(Page.RECAP));
                break;
            case RECAP:
                label(context, content, NabdhStrings.get(context, R.string.NabdhDemoRecap), 23);
                label(context, content, NabdhV1Engine.catchUp(
                        NabdhStrings.get(context, R.string.NabdhDemoMessages), isArabic(context)), 16);
                button(context, content, R.string.NabdhDemoChat, () -> show(Page.CHAT));
                break;
            case FILES:
                label(context, content, NabdhStrings.get(context, R.string.NabdhDemoFiles), 23);
                TextView result = new TextView(context);
                configureLabel(context, result, NabdhStrings.get(context, R.string.NabdhDemoPickSample), 16);
                result.setTag("nabdh-demo-file-verdict");
                result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                button(context, content, R.string.NabdhDemoZip, () ->
                        inspect(context, result, "sample.zip", "application/zip"));
                button(context, content, R.string.NabdhDemoMismatch, () ->
                        inspect(context, result, "sample.png", "image/png"));
                content.addView(result, new LinearLayout.LayoutParams(-1, -2));
                break;
        }
        return scroll;
    }

    private void show(Page next) {
        presentFragment(new NabdhReviewDemoActivity(next));
    }

    private static boolean isArabic(Context context) {
        Locale locale = org.telegram.messenger.LocaleController.getInstance().getCurrentLocale();
        if (locale == null) locale = context.getResources().getConfiguration().getLocales().get(0);
        return "ar".equals(locale.getLanguage());
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static TextView label(Context context, LinearLayout parent, String text, int size) {
        TextView view = new TextView(context);
        configureLabel(context, view, text, size);
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private static void configureLabel(Context context, TextView view, String text, int size) {
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        view.setGravity(isArabic(context) ? Gravity.RIGHT : Gravity.LEFT);
        view.setPadding(dp(8), dp(8), dp(8), dp(8));
    }

    private static void button(Context context, LinearLayout parent, int title, Runnable action) {
        TextView view = label(context, parent, NabdhStrings.get(context, title), 17);
        view.setMinHeight(dp(48));
        view.setGravity(Gravity.CENTER);
        view.setBackground(Theme.getSelectorDrawable(false));
        view.setFocusable(true);
        view.setOnClickListener(clicked -> action.run());
    }

    private static void inspect(Context context, TextView result, String name, String mime) {
        // The mismatched file presents the same bundled ZIP under a PNG filename.
        try (InputStream sample = context.getAssets().open("nabdh-review-sample.zip")) {
            result.setText(NabdhFileGuard.inspect(name, mime, NabdhFileGuard.readHeader(sample),
                    isArabic(context)));
        } catch (IOException unavailable) {
            result.setText(NabdhStrings.get(context, R.string.NabdhDemoSampleError));
        }
    }
}
