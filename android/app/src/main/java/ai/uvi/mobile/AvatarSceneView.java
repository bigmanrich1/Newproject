package ai.uvi.mobile;

import android.content.Context;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.function.BiConsumer;

final class AvatarSceneView extends WebView {
    private static final String BASE_URL = "https://uvi.local/avatar/";
    private static final String HOST = "uvi.local";
    private final BiConsumer<String, String> stateListener;

    AvatarSceneView(Context context, BiConsumer<String, String> stateListener) {
        super(context);
        this.stateListener = stateListener;
        configure();
    }

    private void configure() {
        WebSettings settings = getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setGeolocationEnabled(false);
        setBackgroundColor(0xFF070609);
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
        addJavascriptInterface(new AvatarBridge(), "uviAndroid");
        setWebViewClient(new LocalAvatarClient());
    }

    void loadAvatar() {
        try (InputStream input = getContext().getAssets().open("avatar/index.html")) {
            ByteArrayOutputStream htmlBytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) htmlBytes.write(buffer, 0, count);
            loadDataWithBaseURL(
                    BASE_URL,
                    new String(htmlBytes.toByteArray(), StandardCharsets.UTF_8),
                    "text/html",
                    "UTF-8",
                    null);
        } catch (IOException e) {
            post(() -> stateListener.accept("error", "The bundled avatar page could not be opened."));
        }
    }

    private final class AvatarBridge {
        @JavascriptInterface
        public void avatarState(String state, String detail) {
            post(() -> stateListener.accept(state, detail));
        }
    }

    private final class LocalAvatarClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return !isTrusted(request.getUrl());
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(
                WebView view,
                WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (!isTrusted(uri)) return errorResponse(403, "Forbidden");

            String path = uri.getPath();
            String assetPath;
            String mimeType;
            String encoding = null;
            if ("/avatar/avatar.js".equals(path)) {
                assetPath = "avatar/avatar.js";
                mimeType = "application/javascript";
                encoding = "UTF-8";
            } else if ("/avatar/default.vrm".equals(path)) {
                assetPath = "default.vrm";
                mimeType = "model/gltf-binary";
            } else if (path != null && path.startsWith("/avatar/libs/basis/")) {
                String name = path.substring("/avatar/libs/basis/".length());
                if (!name.matches("[A-Za-z0-9_.-]+")) return errorResponse(404, "Not Found");
                assetPath = "avatar/libs/basis/" + name;
                mimeType = name.endsWith(".wasm") ? "application/wasm" : "application/javascript";
                if (name.endsWith(".js")) encoding = "UTF-8";
            } else {
                return errorResponse(404, "Not Found");
            }

            try {
                return new WebResourceResponse(
                        mimeType,
                        encoding,
                        200,
                        "OK",
                        Collections.emptyMap(),
                        getContext().getAssets().open(assetPath));
            } catch (IOException e) {
                return errorResponse(404, "Not Found");
            }
        }

        @Override
        public void onReceivedError(
                WebView view,
                WebResourceRequest request,
                WebResourceError error) {
            if (request.isForMainFrame()) {
                    post(() -> stateListener.accept("error", "The 3D avatar page failed to load."));
            }
        }

        private boolean isTrusted(Uri uri) {
            return "https".equals(uri.getScheme())
                    && HOST.equals(uri.getHost())
                    && uri.getPort() == -1
                    && uri.getUserInfo() == null;
        }

        private WebResourceResponse errorResponse(int status, String reason) {
            return new WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    status,
                    reason,
                    Collections.emptyMap(),
                    new ByteArrayInputStream(new byte[0]));
        }
    }
}
