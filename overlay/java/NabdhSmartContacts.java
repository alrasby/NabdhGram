package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NabdhSearchText;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tlgen.TLGen_Contact;
import org.telegram.tlgen.TLGen_User;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.NabdhWorkspace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class NabdhSmartContacts {
    private static final int MAX_SAVED = 200;
    private static final int MAX_NOTE = 1000;
    private static final int MAX_CATEGORY = 40;

    private record Entry(long peer, String name, String category, String note, boolean favorite) {}

    private NabdhSmartContacts() {}

    private static String text(BaseFragment page, int resource) {
        return NabdhStrings.get(page.getContext(), resource);
    }

    private static SharedPreferences prefs(Context app, long owner) {
        return app.getSharedPreferences("nabdh_smart_contacts_" + owner, Context.MODE_PRIVATE);
    }

    private static Entry read(SharedPreferences data, long owner, long peer, String name) throws Exception {
        String value = data.getString(Long.toString(peer), null);
        if (value == null) return new Entry(peer, name, "", "", false);
        JSONObject decoded = new JSONObject(NabdhWorkspace.openLocalRecord(value));
        if (decoded.getLong("owner") != owner || decoded.getLong("peer") != peer) {
            throw new IllegalStateException("Contact record belongs to a different account or peer");
        }
        return new Entry(peer, name, decoded.getString("category"), decoded.getString("note"),
                decoded.getBoolean("favorite"));
    }

    private static void write(Context app, long owner, Entry entry) throws Exception {
        SharedPreferences data = prefs(app, owner);
        String key = Long.toString(entry.peer());
        boolean empty = entry.category().isEmpty() && entry.note().isEmpty() && !entry.favorite();
        if (empty) {
            if (!data.edit().remove(key).commit()) throw new IllegalStateException("Contact record removal failed");
            return;
        }
        if (!data.contains(key) && data.getAll().size() >= MAX_SAVED) {
            throw new IllegalStateException("Contact record limit reached");
        }
        JSONObject value = new JSONObject();
        value.put("owner", owner);
        value.put("peer", entry.peer());
        value.put("category", entry.category());
        value.put("note", entry.note());
        value.put("favorite", entry.favorite());
        String encrypted = NabdhWorkspace.sealLocalRecord(value.toString());
        if (!data.edit().putString(key, encrypted).commit()) {
            throw new IllegalStateException("Contact record persistence failed");
        }
    }

    static void show(BaseFragment page) {
        if (page.getParentActivity() == null) return;
        String[] choices = {text(page, R.string.NabdhContactsFavorites),
                text(page, R.string.NabdhContactsSaved), text(page, R.string.NabdhContactsFind)};
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhSmartContacts)).setItems(choices, (dialog, i) ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (i == 2) search(page);
                            else list(page, "", i == 0, true);
                        })).create());
    }

    private static void search(BaseFragment page) {
        if (page.getParentActivity() == null) return;
        LinearLayout form = form(page);
        EditTextBoldCursor query = field(page, form, R.string.NabdhContactsFind, "", 80, true);
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhContactsFind)).setView(form)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.Search), (d, i) ->
                        AndroidUtilities.runOnUIThread(() -> list(page, query.getText().toString(), false, false)))
                .create());
    }

    private static void list(BaseFragment page, String query, boolean favorites, boolean savedOnly) {
        if (page.getParentActivity() == null) return;
        int account = page.getCurrentAccount();
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) return;
        Context app = page.getContext().getApplicationContext();
        MessagesController messages = MessagesController.getInstance(account);
        ArrayList<Entry> contacts = new ArrayList<>();
        for (TLGen_Contact contact : ContactsController.getInstance(account).contacts) {
            TLGen_User user = messages.getUser(contact.user_id);
            if (user != null) contacts.add(new Entry(user.id, UserObject.getUserName(user), "", "", false));
        }
        Utilities.searchQueue.postRunnable(() -> {
            List<Entry> results = new ArrayList<>();
            try {
                SharedPreferences data = prefs(app, owner);
                for (Entry contact : contacts) {
                    if (savedOnly && !data.contains(Long.toString(contact.peer()))) continue;
                    Entry entry = read(data, owner, contact.peer(), contact.name());
                    if (favorites && !entry.favorite()) continue;
                    if (!query.trim().isEmpty() && !NabdhSearchText.contains(entry.name(), query)
                            && !NabdhSearchText.contains(entry.category(), query)) continue;
                    results.add(entry);
                }
                results.sort(Comparator.comparing(Entry::favorite).reversed()
                        .thenComparing(Entry::category, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
                AndroidUtilities.runOnUIThread(() -> display(page, account, owner, results));
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> error(page, account, owner));
            }
        });
    }

    private static boolean active(BaseFragment page, int account, long owner) {
        return page.getParentActivity() != null && !page.isPaused() && page.getCurrentAccount() == account
                && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    private static void display(BaseFragment page, int account, long owner, List<Entry> contacts) {
        if (!active(page, account, owner)) return;
        AlertDialog.Builder dialog = new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(text(page, R.string.NabdhSmartContacts));
        if (contacts.isEmpty()) {
            dialog.setMessage(text(page, R.string.NabdhContactsEmpty));
        } else {
            String[] titles = new String[Math.min(contacts.size(), MAX_SAVED)];
            for (int i = 0; i < titles.length; i++) {
                Entry entry = contacts.get(i);
                titles[i] = entry.name() + (entry.category().isEmpty() ? "" : " · " + entry.category());
            }
            dialog.setItems(titles, (d, i) -> AndroidUtilities.runOnUIThread(() ->
                    edit(page, account, owner, contacts.get(i))));
        }
        page.showDialog(dialog.create());
    }

    static void open(BaseFragment page, long peer) {
        if (page.getParentActivity() == null || peer <= 0) return;
        int account = page.getCurrentAccount();
        long owner = UserConfig.getInstance(account).getClientUserId();
        TLGen_User user = MessagesController.getInstance(account).getUser(peer);
        if (user == null || owner == 0 || !ContactsController.getInstance(account).isContact(peer)) return;
        Context app = page.getContext().getApplicationContext();
        String name = UserObject.getUserName(user);
        Utilities.searchQueue.postRunnable(() -> {
            try {
                Entry entry = read(prefs(app, owner), owner, peer, name);
                AndroidUtilities.runOnUIThread(() -> edit(page, account, owner, entry));
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> error(page, account, owner));
            }
        });
    }

    private static void edit(BaseFragment page, int account, long owner, Entry entry) {
        if (!active(page, account, owner)) return;
        Context app = page.getContext().getApplicationContext();
        LinearLayout form = form(page);
        CheckBox favorite = new CheckBox(page.getParentActivity());
        favorite.setText(text(page, R.string.NabdhContactsFavorite));
        favorite.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, page.getResourceProvider()));
        favorite.setChecked(entry.favorite());
        form.addView(favorite);
        EditTextBoldCursor category = field(page, form, R.string.NabdhReplyCategory,
                entry.category(), MAX_CATEGORY, true);
        EditTextBoldCursor note = field(page, form, R.string.NabdhContactsNote, entry.note(), MAX_NOTE, false);
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setTitle(entry.name()).setView(form)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setNeutralButton(text(page, R.string.NabdhContactsFollowUp),
                        (dialog, which) -> AndroidUtilities.runOnUIThread(() -> chat(page, account, owner, entry.peer())))
                .setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
                    if (!active(page, account, owner)) return;
                    Entry next = new Entry(entry.peer(), entry.name(), category.getText().toString().trim(),
                            note.getText().toString().trim(), favorite.isChecked());
                    Utilities.searchQueue.postRunnable(() -> {
                        try {
                            write(app, owner, next);
                        } catch (Exception e) {
                            AndroidUtilities.runOnUIThread(() -> error(page, account, owner));
                        }
                    });
                }).create());
    }

    private static void chat(BaseFragment page, int account, long owner, long peer) {
        if (!active(page, account, owner)) return;
        Bundle args = new Bundle();
        args.putLong("user_id", peer);
        if (!MessagesController.getInstance(account).checkCanOpenChat(args, page)) return;
        ChatActivity chat = new ChatActivity(args);
        chat.setCurrentAccount(account);
        page.presentFragment(chat);
    }

    private static void error(BaseFragment page, int account, long owner) {
        if (!active(page, account, owner)) return;
        page.showDialog(new AlertDialog.Builder(page.getParentActivity(), page.getResourceProvider())
                .setMessage(text(page, R.string.NabdhContactsSaveError))
                .setPositiveButton(LocaleController.getString(R.string.OK), null).create());
    }

    private static LinearLayout form(BaseFragment page) {
        LinearLayout form = new LinearLayout(page.getParentActivity());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        form.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        return form;
    }

    private static EditTextBoldCursor field(BaseFragment page, LinearLayout form, int label,
                                          String value, int limit, boolean singleLine) {
        EditTextBoldCursor input = new EditTextBoldCursor(page.getParentActivity());
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, page.getResourceProvider()));
        input.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, page.getResourceProvider()));
        input.setSingleLine(singleLine);
        if (!singleLine) input.setMaxLines(5);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        input.setHint(text(page, label));
        input.setText(value);
        form.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return input;
    }
}
