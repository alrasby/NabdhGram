package org.telegram.ui.Components;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.NabdhStrings;
import org.telegram.ui.NotificationsSettingsActivity;
import org.telegram.ui.PrivacyControlActivity;
import org.telegram.ui.SessionsActivity;

import java.util.Locale;

public final class NabdhVisibilityPrivacy {
    private NabdhVisibilityPrivacy() {}

    public static void show(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhVisibilityPrivacy))
                .setItems(new CharSequence[]{
                        NabdhStrings.get(activity, R.string.NabdhVisibilityLastSeen),
                        NabdhStrings.get(activity, R.string.NabdhVisibilityStealth)
                }, (dialog, index) -> AndroidUtilities.runOnUIThread(() -> {
                    if (!fragment.isLastFragment()) return;
                    if (index == 0) {
                        int account = fragment.getCurrentAccount();
                        ContactsController.getInstance(account).loadPrivacySettings();
                        present(fragment, new PrivacyControlActivity(ContactsController.PRIVACY_RULES_TYPE_LASTSEEN));
                    } else {
                        showStories(fragment);
                    }
                }))
                .setNegativeButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null)
                .create());
    }

    public static void openNotifications(BaseFragment fragment) {
        present(fragment, new NotificationsSettingsActivity());
    }

    public static void openSessions(BaseFragment fragment) {
        present(fragment, new SessionsActivity(SessionsActivity.TYPE_DEVICES));
    }

    public static void openPermissions(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null));
        if (intent.resolveActivity(activity.getPackageManager()) != null) activity.startActivity(intent);
    }

    private static void present(BaseFragment source, BaseFragment page) {
        page.setCurrentAccount(source.getCurrentAccount());
        source.presentFragment(page);
    }

    private static void showStories(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        int account = fragment.getCurrentAccount();
        long userId = fragment.getUserConfig().getClientUserId();
        MessagesController messages = MessagesController.getInstance(account);
        ConnectionsManager connection = ConnectionsManager.getInstance(account);
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhVisibilityStealth))
                .setMessage(NabdhStrings.get(activity, R.string.NabdhVisibilityStoryWarning))
                .setNegativeButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null);
        if (fragment.getUserConfig().isPremium()) {
            builder.setPositiveButton(NabdhStrings.get(activity, R.string.NabdhVisibilityActivate), (dialog, ignored) -> {
                if (fragment.getCurrentAccount() != account || fragment.getUserConfig().getClientUserId() != userId
                        || !fragment.getUserConfig().isPremium()
                        || !canActivate(messages.getStoriesController().getStealthMode(), connection.getCurrentTime())) return;
                TL_stories.TL_stories_activateStealthMode request = new TL_stories.TL_stories_activateStealthMode();
                request.past = true;
                request.future = true;
                connection.sendRequest(request, (response, error) -> {
                    TLRPC.Updates updates = response instanceof TLRPC.Updates result ? result : null;
                    boolean confirmed = false;
                    if (updates != null) {
                        for (TLRPC.Update update : updates.updates) {
                            if (update instanceof TL_stories.TL_updateStoriesStealthMode stealth
                                    && stealth.stealth_mode != null) {
                                confirmed = true;
                                break;
                            }
                        }
                    }
                    boolean serverConfirmed = confirmed;
                    if (serverConfirmed) {
                        Utilities.stageQueue.postRunnable(() -> messages.processUpdates(updates, false));
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        if (fragment.getCurrentAccount() != account
                                || fragment.getUserConfig().getClientUserId() != userId) return;
                        if (fragment.getParentActivity() != activity || !fragment.isLastFragment()) return;
                        if (serverConfirmed) {
                            showStoryResult(fragment, activity, R.string.NabdhVisibilityConfirmed);
                        } else {
                            showStoryResult(fragment, activity, R.string.NabdhVisibilityUnconfirmed);
                        }
                    });
                });
            });
        }
        AlertDialog dialog = builder.create();
        if (fragment.showDialog(dialog) == null) return;
        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing() || fragment.getCurrentAccount() != account
                        || fragment.getUserConfig().getClientUserId() != userId) return;
                TL_stories.TL_storiesStealthMode state = messages.getStoriesController().getStealthMode();
                int now = connection.getCurrentTime();
                String warning = NabdhStrings.get(activity, R.string.NabdhVisibilityStoryWarning);
                if (!fragment.getUserConfig().isPremium()) {
                    dialog.setMessage(warning + "\n\n" + NabdhStrings.get(activity, R.string.NabdhVisibilityPremium));
                    return;
                }
                int active = state == null ? 0 : Math.max(0, state.active_until_date - now);
                int cooldown = state == null ? 0 : Math.max(0, state.cooldown_until_date - now);
                dialog.setMessage(warning + "\n\n"
                        + formatted(activity, R.string.NabdhVisibilityTimeLeft, active) + "\n"
                        + formatted(activity, R.string.NabdhVisibilityCooldown, cooldown));
                android.view.View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (button != null) button.setEnabled(canActivate(state, now));
                AndroidUtilities.runOnUIThread(this, 1000);
            }
        };
        refresh.run();
    }

    private static void showStoryResult(BaseFragment fragment, Activity activity, int message) {
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhVisibilityStealth))
                .setMessage(NabdhStrings.get(activity, message))
                .setPositiveButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null)
                .create());
    }

    private static boolean canActivate(TL_stories.TL_storiesStealthMode state, int now) {
        return state == null || (state.active_until_date <= now && state.cooldown_until_date <= now);
    }

    private static String formatted(Activity activity, int label, int seconds) {
        return String.format(Locale.ROOT, NabdhStrings.get(activity, label),
                String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
    }
}
