package com.mahdi.spidervpn;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.ConsoleMessage;
import android.util.Log;

public class MainActivity extends Activity {
    private static final int VPN_REQUEST_CODE = 4107;
    private WebView webView;
    private String pendingConfig = "";

    private final class SpiderBridge {
        @JavascriptInterface
        public void connect(String config) {
            if (config == null || config.trim().isEmpty()) return;
            pendingConfig = config.trim();
            runOnUiThread(() -> requestVpnPermission());
        }

        @JavascriptInterface
        public void disconnect() {
            runOnUiThread(() -> {
                Intent i = new Intent(MainActivity.this, SpiderVpnService.class);
                i.setAction(SpiderVpnService.ACTION_DISCONNECT);
                startService(i);
            });
        }

        @JavascriptInterface
        public String getStatus() {
            return getSharedPreferences(SpiderVpnService.PREFS, MODE_PRIVATE)
                    .getString("status", "disconnected");
        }

        @JavascriptInterface
        public String getError() {
            return getSharedPreferences(SpiderVpnService.PREFS, MODE_PRIVATE)
                    .getString("error", "");
        }

        @JavascriptInterface
        public boolean isConnected() {
            return "connected".equals(getStatus());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.addJavascriptInterface(new SpiderBridge(), "SpiderNative");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                Log.e("SpiderVPN", message.message());
                return true;
            }
        });
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void requestVpnPermission() {
        Intent permissionIntent = VpnService.prepare(this);
        if (permissionIntent != null) {
            startActivityForResult(permissionIntent, VPN_REQUEST_CODE);
        } else {
            startVpnService();
        }
    }

    private void startVpnService() {
        if (pendingConfig.isEmpty()) return;
        Intent service = new Intent(this, SpiderVpnService.class);
        service.setAction(SpiderVpnService.ACTION_CONNECT);
        service.putExtra(SpiderVpnService.EXTRA_CONFIG, pendingConfig);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        pendingConfig = "";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST_CODE) {
            if (resultCode == RESULT_OK) {
                startVpnService();
            } else {
                pendingConfig = "";
                if (webView != null) {
                    webView.evaluateJavascript(
                        "window.SpiderNativePermissionDenied && window.SpiderNativePermissionDenied()", null);
                }
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}
