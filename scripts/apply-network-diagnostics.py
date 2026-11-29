#!/usr/bin/env python3
"""Refresh the native Telegram connection promptly after Android network changes."""
from pathlib import Path
import sys


def once(source, old, new, label):
    if source.count(old) != 1:
        raise SystemExit(f"Pinned Telegram network anchor changed: {label}")
    return source.replace(old, new, 1)


def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: apply-network-diagnostics.py TELEGRAM_SOURCE")
    java = Path(sys.argv[1]).resolve() / "TMessagesProj/src/main/java/org/telegram"
    loader = java / "messenger/ApplicationLoader.java"
    source = loader.read_text(encoding="utf-8")
    start = source.index("            BroadcastReceiver networkStateReceiver = new BroadcastReceiver() {")
    end_marker = "            ApplicationLoader.applicationContext.registerReceiver(networkStateReceiver, filter);"
    end = source.index(end_marker, start) + len(end_marker)
    source = source[:start] + """            if (!registerNabdhDefaultNetworkCallback()) {
                BroadcastReceiver networkStateReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        scheduleNabdhNetworkRefresh();
                    }
                };
                IntentFilter filter = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
                ApplicationLoader.applicationContext.registerReceiver(networkStateReceiver, filter);
            }""" + source[end:]
    start = source.index("                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {", source.index(
        "    private static void ensureCurrentNetworkGet(boolean force)"))
    end = source.index("            } catch (Throwable ignore)", start)
    source = source[:start] + source[end:]
    source = once(source, """    private static long lastNetworkCheck = -1;
    private static void ensureCurrentNetworkGet() {
        final long now = System.currentTimeMillis();
        ensureCurrentNetworkGet(now - lastNetworkCheck > 5000);
        lastNetworkCheck = now;
    }""", """    private static final Runnable nabdhNetworkRefresh = () -> {
        ensureCurrentNetworkGet(true);
        lastKnownNetworkType = -1;
        boolean online = isNetworkOnline();
        int type = getCurrentNetworkType();
        boolean slow = isConnectionSlow();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            ConnectionsManager.getInstance(a).checkConnection(online, type, slow);
            FileLoader.getInstance(a).onNetworkChanged(slow);
        }
    };

    private static void scheduleNabdhNetworkRefresh() {
        // Default-network changes may deliver several callbacks for one handoff.
        AndroidUtilities.cancelRunOnUIThread(nabdhNetworkRefresh);
        AndroidUtilities.runOnUIThread(nabdhNetworkRefresh, 120);
    }

    private static boolean registerNabdhDefaultNetworkCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || connectivityManager == null) return false;
        ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
            private boolean validated;

            @Override
            public void onAvailable(@NonNull Network network) {
                validated = false;
                scheduleNabdhNetworkRefresh();
            }

            @Override
            public void onLost(@NonNull Network network) {
                scheduleNabdhNetworkRefresh();
            }

            @Override
            public void onLinkPropertiesChanged(@NonNull Network network,
                    @NonNull android.net.LinkProperties properties) {
                scheduleNabdhNetworkRefresh();
            }

            @Override
            public void onCapabilitiesChanged(@NonNull Network network,
                    @NonNull NetworkCapabilities capabilities) {
                lastKnownNetworkType = -1;
                boolean nowValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                if (validated != nowValidated) {
                    validated = nowValidated;
                    scheduleNabdhNetworkRefresh();
                }
            }
        };
        try {
            connectivityManager.registerDefaultNetworkCallback(callback);
            return true;
        } catch (RuntimeException unsupported) {
            return false;
        }
    }

    private static volatile long lastNetworkCheck = -5001L;
    private static void ensureCurrentNetworkGet() {
        final long now = SystemClock.elapsedRealtime();
        ensureCurrentNetworkGet(now - lastNetworkCheck > 5000);
    }""", "network snapshot lifecycle")
    source = once(source, "    private static int lastKnownNetworkType = -1;",
                  "    private static volatile int lastKnownNetworkType = -1;", "callback cache visibility")
    source = once(source, """                currentNetworkInfo = connectivityManager.getActiveNetworkInfo();
            } catch (Throwable ignore)""", """                currentNetworkInfo = connectivityManager.getActiveNetworkInfo();
                lastNetworkCheck = SystemClock.elapsedRealtime();
            } catch (Throwable ignore)""", "monotonic network snapshot timestamp")
    source = once(source, "    private static volatile  ConnectivityManager.NetworkCallback networkCallback;\n",
                  "", "remove superseded lazy callback")
    loader.write_text(source, encoding="utf-8")

    manager = java / "tgnet/ConnectionsManager.java"
    source = manager.read_text(encoding="utf-8")
    source = once(source, """    public void checkConnection() {
        byte selectedStrategy = getIpStrategy();
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("selected ip strategy " + selectedStrategy);
        }
        native_setIpStrategy(currentAccount, selectedStrategy);
        native_setNetworkAvailable(currentAccount, ApplicationLoader.isNetworkOnline(), ApplicationLoader.getCurrentNetworkType(), ApplicationLoader.isConnectionSlow());
    }""", """    public void checkConnection() {
        checkConnection(ApplicationLoader.isNetworkOnline(),
                ApplicationLoader.getCurrentNetworkType(), ApplicationLoader.isConnectionSlow());
    }

    public void checkConnection(boolean online, int networkType, boolean slow) {
        byte selectedStrategy = getIpStrategy();
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("NabdhGram network state=" + getConnectionState()
                    + " online=" + online + " type=" + networkType + " slow=" + slow
                    + " ipStrategy=" + selectedStrategy);
        }
        native_setIpStrategy(currentAccount, selectedStrategy);
        native_setNetworkAvailable(currentAccount, online, networkType, slow);
    }""", "native connection update")
    manager.write_text(source, encoding="utf-8")

    for file in ("ui/ProxyListActivity.java", "messenger/ProxyRotationController.java"):
        proxy = java / file
        source = once(proxy.read_text(encoding="utf-8"),
            "proxyInfo.checking || SystemClock.elapsedRealtime() - proxyInfo.availableCheckTime < 2 * 60 * 1000",
            "proxyInfo.checking || (proxyInfo.availableCheckTime != 0\n"
            "                    && SystemClock.elapsedRealtime() - proxyInfo.availableCheckTime < 2 * 60 * 1000)",
            f"{file}: probe a new proxy immediately without changing the retry interval")
        proxy.write_text(source, encoding="utf-8")
    print("PASS: Android default-network handoffs feed native Telegram; proxy retries retain their existing interval")


if __name__ == "__main__":
    main()
