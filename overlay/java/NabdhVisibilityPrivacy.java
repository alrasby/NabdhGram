package org.telegram.ui.Components;

import android.app.Activity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.TLGen_Update;
import org.telegram.tlgen.TLGen_Updates;
import org.telegram.tlgen.TLGen_StoriesStealthMode;
import org.telegram.tlgen.TLGen_Update_updateStoriesStealthMode;
import org.telegram.tlgen.TLMethod_stories_activateStealthMode;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.NabdhStrings;
import org.telegram.ui.PremiumPreviewFragment;
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet;

import java.util.Locale;

public final class NabdhVisibilityPrivacy {
    private NabdhVisibilityPrivacy() {}

    private static final String QUIET_STORIES = "nabdh_quiet_stories";

    public static boolean quietStoriesEnabled() {
        return MessagesController.getGlobalMainSettings().getBoolean(QUIET_STORIES, false);
    }

    public static void showQuietStories(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        boolean enabled = quietStoriesEnabled();
        String on = NabdhStrings.get(activity, R.string.NabdhQuietStoriesOn);
        String off = NabdhStrings.get(activity, R.string.NabdhQuietStoriesOff);
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(NabdhStrings.get(activity, R.string.NabdhQuietStories))
                .setItems(new String[]{enabled ? "✓ " + on : on, enabled ? off : "✓ " + off},
                        (dialog, which) -> MessagesController.getGlobalMainSettings().edit()
                                .putBoolean(QUIET_STORIES, which == 0).apply())
                .setNegativeButton(NabdhStrings.get(activity, R.string.NabdhV1Close), null)
                .create());
    }

    public static void showStories(BaseFragment fragment) {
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
                TLMethod_stories_activateStealthMode request = new TLMethod_stories_activateStealthMode();
                request.past = true;
                request.future = true;
                connection.sendRequest(request, (response, error) -> {
                    TLGen_Updates updates = response instanceof TLGen_Updates result ? result : null;
                    boolean confirmed = false;
                    if (updates != null) {
                        for (TLGen_Update update : updates.updates) {
                            if (update instanceof TLGen_Update_updateStoriesStealthMode stealth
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
        } else {
            builder.setPositiveButton(NabdhStrings.get(activity, R.string.NabdhVisibilityViewPremium),
                    (dialog, which) -> AndroidUtilities.runOnUIThread(() -> {
                        if (fragment.getParentActivity() != activity || !fragment.isLastFragment()
                                || fragment.getCurrentAccount() != account
                                || fragment.getUserConfig().getClientUserId() != userId) return;
                        fragment.showDialog(new PremiumFeatureBottomSheet(fragment,
                                PremiumPreviewFragment.PREMIUM_FEATURE_STORIES, false));
                    }));
        }
        AlertDialog dialog = builder.create();
        if (fragment.showDialog(dialog) == null) return;
        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing() || fragment.getCurrentAccount() != account
                        || fragment.getUserConfig().getClientUserId() != userId) return;
                TLGen_StoriesStealthMode state = messages.getStoriesController().getStealthMode();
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

    private static boolean canActivate(TLGen_StoriesStealthMode state, int now) {
        return state == null || (state.active_until_date <= now && state.cooldown_until_date <= now);
    }

    private static String formatted(Activity activity, int label, int seconds) {
        return String.format(Locale.ROOT, NabdhStrings.get(activity, label),
                String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
    }
}
