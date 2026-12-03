#!/usr/bin/env python3
"""Keep Android's package installer on the APK attachment path."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("Usage: apply-nabdh-apk-attachments.py TELEGRAM_SOURCE")
root = Path(sys.argv[1]) / "TMessagesProj/src/main"
utilities = root / "java/org/telegram/messenger/AndroidUtilities.java"
source = utilities.read_text(encoding="utf-8")


def replace(old, new):
    global source
    if source.count(old) != 1:
        raise SystemExit("APK attachment overlay anchor drift: " + old.splitlines()[0])
    source = source.replace(old, new, 1)


open_for_view = "    public static boolean openForView(File f, String fileName, String mimeType,"
replace(open_for_view, """    private static final String NABDH_APK_MIME = "application/vnd.android.package-archive";

    private static boolean isNabdhApkFileName(String fileName) {
        return fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".apk");
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private static boolean declaresNabdhInstallPermission(Activity activity) {
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(
                    activity.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) {
                for (String permission : info.requestedPermissions) {
                    if (android.Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(permission)) {
                        return true;
                    }
                }
            }
        } catch (PackageManager.NameNotFoundException e) {
            FileLog.e(e);
        }
        return false;
    }

    private static void showNabdhApkUseFiles(Activity activity, Theme.ResourcesProvider resourcesProvider) {
        new AlertDialog.Builder(activity, resourcesProvider)
                .setTitle(getString(R.string.AppName))
                .setMessage(org.telegram.ui.NabdhStrings.get(activity, R.string.NabdhApkUseFiles))
                .setPositiveButton(getString(R.string.OK), null)
                .show();
    }

""" + open_for_view)

start = source.index(open_for_view)
end = source.index("    public static boolean openForView(MessageObject message,", start)
method = source[start:end]
if method.count("if (restrict && MessageObject.isV(ext))") != 1:
    raise SystemExit("APK attachment overlay restriction guard drift")
updated = method.replace(
    "realMimeType = myMime.getMimeTypeFromExtension(ext.toLowerCase());",
    "realMimeType = isNabdhApkFileName(fileName) ? NABDH_APK_MIME\n"
    "                        : myMime.getMimeTypeFromExtension(ext.toLowerCase(Locale.ROOT));",
)
old_apk = """            if (realMimeType != null && realMimeType.equals("application/vnd.android.package-archive")) {
                if (restrict) return true;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ApplicationLoader.applicationContext.getPackageManager().canRequestPackageInstalls()) {
                    AlertsCreator.createApkRestrictedDialog(activity, resourcesProvider).show();
                    return true;
                }
            }"""
new_apk = """            final boolean isApk = NABDH_APK_MIME.equalsIgnoreCase(realMimeType)
                    || (idx == -1 && NABDH_APK_MIME.equalsIgnoreCase(mimeType));
            if (isApk) {
                if (restrict) {
                    return true;
                }
                realMimeType = NABDH_APK_MIME;
                if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                    return false;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        && !activity.getPackageManager().canRequestPackageInstalls()) {
                    if (declaresNabdhInstallPermission(activity)) {
                        AlertsCreator.createApkRestrictedDialog(activity, resourcesProvider).show();
                    } else {
                        showNabdhApkUseFiles(activity, resourcesProvider);
                    }
                    return true;
                }
            }"""
if updated.count(old_apk) != 1:
    raise SystemExit("APK attachment overlay permission guard drift")
updated = updated.replace(old_apk, new_apk)
catch = """                } catch (Exception e) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {"""
if updated.count(catch) != 1:
    raise SystemExit("APK attachment overlay MIME fallback drift")
updated = updated.replace(catch, """                } catch (Exception e) {
                    if (isApk) {
                        FileLog.e(e);
                        showNabdhApkUseFiles(activity, resourcesProvider);
                        return true;
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {""")
replace(method, updated)

replace(
    """            if (parentFragment != null && f.getName().toLowerCase().endsWith("attheme")) {""",
    """            if (isNabdhApkFileName(message.getFileName()) || isNabdhApkFileName(fileName)
                    || NABDH_APK_MIME.equalsIgnoreCase(document.mime_type)) {
                openForView(message, activity, parentFragment == null ? null : parentFragment.getResourceProvider(), false);
                return;
            }
            if (parentFragment != null && f.getName().toLowerCase().endsWith("attheme")) {""",
)
replace(
    """        File f = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(media, true);
        if (f != null && f.exists()) {""",
    """        File f = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(media, true);
        String apkMime = media instanceof TLRPC.Document ? ((TLRPC.Document) media).mime_type : null;
        if (isNabdhApkFileName(fileName) || NABDH_APK_MIME.equalsIgnoreCase(apkMime)) {
            return openForView(f, fileName, apkMime, activity, null, false);
        }
        if (f != null && f.exists()) {""",
)

utilities.write_text(source, encoding="utf-8")
for locale, message in {
    "values": "To install this APK, save it to Downloads from the attachment menu, then open it in your Files app.",
    "values-ar": "لتثبيت هذا التطبيق، احفظ ملف APK في التنزيلات من قائمة المرفق، ثم افتحه في تطبيق الملفات.",
}.items():
    path = root / "res" / locale / "nabdh_apk_attachments.xml"
    if path.exists():
        raise SystemExit("APK attachment strings already exist: " + str(path))
    path.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <string name="NabdhApkUseFiles">{message}</string>\n</resources>\n',
        encoding="utf-8",
    )
print("PASS: APK attachments route through the Android installer or show Downloads guidance")
