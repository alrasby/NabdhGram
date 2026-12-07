#!/usr/bin/env python3
"""Expose Telegram Test DC login on Play builds with no active accounts."""
from pathlib import Path
from xml.sax.saxutils import escape
import sys

root = Path(sys.argv[1]) / "TMessagesProj/src/main"
path = root / "java/org/telegram/ui/LoginActivity.java"
source = path.read_text(encoding="utf-8")

def replace(old, new):
    global source
    if source.count(old) != 1:
        raise SystemExit(f"Play review overlay: expected one occurrence of {old[:100]!r}")
    source = source.replace(old, new, 1)

replace("    private boolean pendingSwitchingAccount;", """    private boolean nabdhReviewSwitching;

    private boolean nabdhReviewAvailable(Context context) {
        if (activityMode != MODE_LOGIN || newAccount
                || UserConfig.getActivatedAccountsCount() != 0) return false;
        try {
            android.os.Bundle metadata = context.getPackageManager().getApplicationInfo(
                    context.getPackageName(), PackageManager.GET_META_DATA).metaData;
            return metadata != null && metadata.getBoolean("net.nabdhserv.nabdhgram.PLAY_REVIEW");
        } catch (PackageManager.NameNotFoundException unavailable) {
            return false;
        }
    }

    private boolean nabdhHasActiveTestAccount() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()
                    && ConnectionsManager.getInstance(a).isTestBackend()) return true;
        }
        return false;
    }

    private boolean pendingSwitchingAccount;""")

replace("        if (res.future_auth_token != null) {", """        if (getConnectionsManager().isTestBackend()) {
            // Test sessions never contribute a reusable token to production login.
            res.future_auth_token = null;
        }
        if (res.future_auth_token != null) {""")
replace("        UserConfig.getInstance(currentAccount).syncContacts = syncContacts;",
        "        UserConfig.getInstance(currentAccount).syncContacts = syncContacts && !getConnectionsManager().isTestBackend();")
replace("                || currentViewNum != VIEW_PHONE_INPUT) return;\n        if (nabdhQrDialog", """                || currentViewNum != VIEW_PHONE_INPUT || nabdhReviewSwitching
                || getConnectionsManager().isTestBackend() || nabdhHasActiveTestAccount()) return;
        if (nabdhQrDialog""")

replace("        private CheckBoxCell testBackendCheckBox;", """        private CheckBoxCell testBackendCheckBox;

        private void nabdhSwitchReviewBackend(CheckBoxCell cell, boolean enable) {
            Context context = getParentActivity();
            if (context == null || !nabdhReviewAvailable(context) || nabdhReviewSwitching
                    || nextPressed || phoneNumberConfirmView != null || nabdhQrDialog != null) return;
            if (getMessagesController().isNabdhLogoutPending()) {
                needShowAlert(NabdhStrings.get(context, R.string.NabdhReviewMode),
                        NabdhStrings.get(context, R.string.NabdhReviewWaitForLogout));
                return;
            }
            nabdhReviewSwitching = true;
            cell.setEnabled(false);
            getConnectionsManager().switchBackend(false);
            nabdhAwaitReviewBackend(cell, enable, android.os.SystemClock.elapsedRealtime() + 5000L);
        }

        private void nabdhAwaitReviewBackend(CheckBoxCell cell, boolean enable, long deadline) {
            if (isFinished || getParentActivity() == null) {
                nabdhReviewSwitching = false;
                return;
            }
            boolean connectedToTest = getConnectionsManager().isTestBackend();
            if (connectedToTest != enable && android.os.SystemClock.elapsedRealtime() < deadline) {
                AndroidUtilities.runOnUIThread(() -> nabdhAwaitReviewBackend(cell, enable, deadline), 50L);
                return;
            }
            nabdhReviewSwitching = false;
            testBackend = connectedToTest;
            cell.setEnabled(true);
            cell.setChecked(connectedToTest, false);
            phoneField.setText("");
            codeField.setText(connectedToTest ? "999" : "");
            if (connectedToTest != enable) {
                needShowAlert(NabdhStrings.get(getContext(), R.string.NabdhReviewMode),
                        NabdhStrings.get(getContext(), R.string.NabdhReviewUnavailable));
            } else if (enable) {
                needShowAlert(NabdhStrings.get(getContext(), R.string.NabdhReviewMode),
                        NabdhStrings.get(getContext(), R.string.NabdhReviewInstructions));
            }
        }""")
replace("            if (allowTestBackend && activityMode == MODE_LOGIN && getConnectionsManager().isTestBackend()) {", """            if (nabdhReviewAvailable(context)) {
                testBackend = getConnectionsManager().isTestBackend();
                testBackendCheckBox = new CheckBoxCell(context, 2);
                testBackendCheckBox.setText(NabdhStrings.get(context, R.string.NabdhReviewMode),
                        "", testBackend, false);
                addView(testBackendCheckBox, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT,
                        LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 16, 4, 92, 0));
                testBackendCheckBox.setOnClickListener(view ->
                        nabdhSwitchReviewBackend(testBackendCheckBox, !getConnectionsManager().isTestBackend()));
            } else if (allowTestBackend && activityMode == MODE_LOGIN && getConnectionsManager().isTestBackend()) {""")

anchor = """            String phoneNumber = "+" + codeField.getText() + " " + phoneField.getText();
            if (!confirmedNumber) {"""
replace(anchor, """            boolean nabdhTestBackend = getConnectionsManager().isTestBackend();
            if (nabdhReviewSwitching) return;
            if (activityMode == MODE_LOGIN && !nabdhTestBackend && nabdhHasActiveTestAccount()) {
                needShowAlert(NabdhStrings.get(getContext(), R.string.NabdhReviewMode),
                        NabdhStrings.get(getContext(), R.string.NabdhReviewSignOut));
                return;
            }
            String nabdhPhone = PhoneFormat.stripExceptNumbers(codeField.getText().toString()
                    + phoneField.getText().toString());
            boolean nabdhTestNumber = nabdhPhone.matches("99966[1-3][0-9]{4}");
            if (nabdhTestNumber != nabdhTestBackend) {
                needShowAlert(NabdhStrings.get(getContext(), R.string.NabdhReviewMode),
                        NabdhStrings.get(getContext(), nabdhTestBackend
                                ? R.string.NabdhReviewInstructions : R.string.NabdhReviewUseTestMode));
                return;
            }
            String phoneNumber = "+" + codeField.getText() + " " + phoneField.getText();
            if (!confirmedNumber && !nabdhTestBackend) {""")
replace("            boolean simcardAvailable = AndroidUtilities.isSimAvailable();\n", "            boolean simcardAvailable = !nabdhTestBackend && AndroidUtilities.isSimAvailable();\n")
replace("countryState == COUNTRY_STATE_INVALID && !BuildVars.DEBUG_VERSION", "countryState == COUNTRY_STATE_INVALID && !nabdhTestNumber && !BuildVars.DEBUG_VERSION")
replace("            if (countryState == COUNTRY_STATE_EMPTY) {", "            if (countryState == COUNTRY_STATE_EMPTY && !nabdhTestNumber) {")
replace("            settings.allow_app_hash = PushListenerController.GooglePushListenerServiceProvider.INSTANCE.hasServices();",
        "            settings.allow_app_hash = !nabdhTestBackend && PushListenerController.GooglePushListenerServiceProvider.INSTANCE.hasServices();")
replace("            ArrayList<TLRPC.TL_auth_authorization> loginTokens = AuthTokensHelper.getSavedLogInTokens();",
        "            ArrayList<TLRPC.TL_auth_authorization> loginTokens = nabdhTestBackend ? null : AuthTokensHelper.getSavedLogInTokens();")
replace("            ArrayList<TLRPC.TL_auth_loggedOut> tokens = AuthTokensHelper.getSavedLogOutTokens();",
        "            ArrayList<TLRPC.TL_auth_loggedOut> tokens = nabdhTestBackend ? null : AuthTokensHelper.getSavedLogOutTokens();")
replace("            if (numberFilled || activityMode != MODE_LOGIN) {",
        "            if (numberFilled || activityMode != MODE_LOGIN || getConnectionsManager().isTestBackend()) {")

path.write_text(source, encoding="utf-8")

controller = root / "java/org/telegram/messenger/MessagesController.java"
source = controller.read_text(encoding="utf-8")
replace("    public void performLogout(int type) {", """    private volatile boolean nabdhLogoutPending;

    public boolean isNabdhLogoutPending() {
        return nabdhLogoutPending;
    }

    public void performLogout(int type) {""")
replace("""            TLRPC.TL_auth_logOut req = new TLRPC.TL_auth_logOut();
            getConnectionsManager().sendRequest(req, (response, error) -> {
                getConnectionsManager().cleanup(false);
                AndroidUtilities.runOnUIThread(() -> {
                    if (response instanceof TLRPC.TL_auth_loggedOut) {""", """            TLRPC.TL_auth_logOut req = new TLRPC.TL_auth_logOut();
            final boolean testSession = getConnectionsManager().isTestBackend();
            nabdhLogoutPending = true;
            getConnectionsManager().sendRequest(req, (response, error) -> {
                getConnectionsManager().cleanup(false);
                AndroidUtilities.runOnUIThread(() -> {
                    nabdhLogoutPending = false;
                    if (!testSession && response instanceof TLRPC.TL_auth_loggedOut) {""")
controller.write_text(source, encoding="utf-8")

translations = {
    "NabdhReviewMode": ("Google Play review mode", "وضع المراجعة على Google Play"),
    "NabdhReviewInstructions": (
        "Enter the reserved test number from Google Play Console. This mode connects to the Telegram test network.",
        "أدخل رقم الاختبار المخصص من Google Play Console. يتصل هذا الوضع بشبكة Telegram التجريبية."),
    "NabdhReviewUnavailable": ("Could not switch networks. Try again.",
                                "تعذر تبديل الشبكة. حاول مرة أخرى."),
    "NabdhReviewUseTestMode": ("Enable review mode to use a Telegram test number.",
                               "فعّل وضع المراجعة لاستخدام رقم Telegram تجريبي."),
    "NabdhReviewWaitForLogout": ("Wait for sign-out to finish before switching networks.",
                                  "انتظر حتى يكتمل تسجيل الخروج قبل تبديل الشبكة."),
    "NabdhReviewSignOut": ("Log out of the test account before adding a personal account.",
                            "سجّل الخروج من حساب الاختبار قبل إضافة حساب شخصي."),
}
for i, locale in enumerate(("values", "values-ar")):
    xml = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    xml += [f'    <string name="{key}">{escape(text[i])}</string>'
            for key, text in translations.items()]
    (root / "res" / locale / "nabdh_review.xml").write_text(
        "\n".join(xml + ["</resources>", ""]), encoding="utf-8")
print("PASS: Play-only review entry and Test DC login boundaries installed")
