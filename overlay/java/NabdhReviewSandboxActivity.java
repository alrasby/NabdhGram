package org.telegram.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayInputStream;
import java.util.Collections;

public final class NabdhReviewSandboxActivity extends BaseFragment {
    private static final int MICROPHONE_REQUEST = 46812;
    private static final int DEMO_TOOLS = 1;
    private WebView browser;
    private PermissionRequest microphoneRequest;
    private Uri origin;

    public static boolean isConfigured(Context context) {
        return NabdhReviewDemoActivity.isAvailable(context)
                && !context.getString(R.string.NabdhReviewSandboxUrl).isEmpty();
    }

    @Override
    public boolean onFragmentCreate() {
        return isConfigured(org.telegram.messenger.ApplicationLoader.applicationContext)
                && super.onFragmentCreate();
    }

    @Override
    public WebView createView(Context context) {
        origin = Uri.parse(context.getString(R.string.NabdhReviewSandboxUrl));
        actionBar.setTitle(NabdhStrings.get(context, R.string.NabdhReviewSandboxTitle));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.createMenu().addItem(DEMO_TOOLS, R.drawable.ic_ab_other)
                .setContentDescription(NabdhStrings.get(context, R.string.NabdhDemoOpen));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
                if (id == DEMO_TOOLS) presentFragment(new NabdhReviewDemoActivity());
            }
        });

        browser = new WebView(context);
        browser.getSettings().setJavaScriptEnabled(true);
        browser.getSettings().setAllowFileAccess(false);
        browser.getSettings().setAllowContentAccess(false);
        browser.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !isSandboxOrigin(request.getUrl());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (isSandboxOrigin(request.getUrl())) return null;
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
        });
        browser.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                requestMicrophone(request);
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (microphoneRequest == request) microphoneRequest = null;
            }
        });
        browser.loadUrl(origin.toString());
        fragmentView = browser;
        return browser;
    }

    private boolean isSandboxOrigin(Uri uri) {
        if (origin == null || uri == null || !"https".equals(uri.getScheme())
                || !origin.getHost().equals(uri.getHost())) return false;
        int port = uri.getPort() == -1 ? 443 : uri.getPort();
        return port == (origin.getPort() == -1 ? 443 : origin.getPort());
    }

    private void requestMicrophone(PermissionRequest request) {
        Activity activity = getParentActivity();
        String[] resources = request.getResources();
        if (activity == null || microphoneRequest != null || !isSandboxOrigin(request.getOrigin())
                || resources.length != 1 || !PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resources[0])) {
            request.deny();
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            request.grant(resources);
            return;
        }
        microphoneRequest = request;
        activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_REQUEST);
    }

    @Override
    public void onRequestPermissionsResultFragment(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResultFragment(requestCode, permissions, results);
        if (requestCode != MICROPHONE_REQUEST || microphoneRequest == null) return;
        PermissionRequest request = microphoneRequest;
        microphoneRequest = null;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED
                && browser != null && isSandboxOrigin(Uri.parse(browser.getUrl() == null ? "" : browser.getUrl()))) {
            request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        } else {
            request.deny();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (browser != null) {
            if (microphoneRequest == null) {
                browser.evaluateJavascript("window.dispatchEvent(new Event('nabdh-review-pause'))", null);
            }
            browser.onPause();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (browser != null) browser.onResume();
    }

    @Override
    public void onFragmentDestroy() {
        if (microphoneRequest != null) {
            microphoneRequest.deny();
            microphoneRequest = null;
        }
        if (browser != null) {
            browser.stopLoading();
            browser.destroy();
            browser = null;
        }
        super.onFragmentDestroy();
    }
}
