package com.example.nochbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    // Цвета оформления: меняйте здесь
    private static final int BG = Color.parseColor("#101418");
    private static final int BAR = Color.parseColor("#1A2027");
    private static final int FIELD = Color.parseColor("#27303A");
    private static final int TEXT = Color.parseColor("#E8EEF4");
    private static final int ACCENT = Color.parseColor("#5EEAD4");

    private static final String SEARCH = "https://duckduckgo.com/?q=";
    private static final String HOME = "https://duckduckgo.com/";
    private static final int PICK_FILE = 1;

    // Рекламные и трекинговые домены (вместе с поддоменами). Список можно расширять.
    private static final Set<String> BLOCKED = new HashSet<>(Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "google-analytics.com", "googletagservices.com", "adservice.google.com",
            "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "taboola.com",
            "outbrain.com", "pubmatic.com", "rubiconproject.com", "openx.net",
            "amazon-adsystem.com", "scorecardresearch.com", "quantserve.com",
            "moatads.com", "adform.net", "smartadserver.com", "mgid.com",
            "an.yandex.ru", "mc.yandex.ru", "yandexadexchange.net", "adfox.ru",
            "ad.mail.ru", "top-fwz1.mail.ru", "adriver.ru", "popads.net",
            "propellerads.com", "unityads.unity3d.com", "applovin.com"));

    private final List<WebView> tabs = new ArrayList<>();
    private int current = 0;
    private volatile boolean adBlock = true;

    private FrameLayout container;
    private EditText address;
    private ProgressBar progress;
    private TextView tabsButton;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("browser", MODE_PRIVATE);
        adBlock = prefs.getBoolean("adBlock", true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("Поиск или адрес");
        address.setTextColor(TEXT);
        address.setHintTextColor(Color.GRAY);
        address.setTextSize(15);
        address.setSelectAllOnFocus(true);
        address.setInputType(EditorInfo.TYPE_CLASS_TEXT | EditorInfo.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(FIELD);
        pill.setCornerRadius(dp(22));
        address.setBackground(pill);
        address.setPadding(dp(16), dp(10), dp(16), dp(10));
        address.setOnEditorActionListener((v, action, event) -> {
            open(address.getText().toString());
            return true;
        });
        LinearLayout top = new LinearLayout(this);
        top.setBackgroundColor(BAR);
        top.setPadding(dp(8), dp(8), dp(8), dp(8));
        top.addView(address, new LinearLayout.LayoutParams(-1, -2));
        root.addView(top);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.getProgressDrawable().setTint(ACCENT);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setBackgroundColor(BAR);
        button(bottom, "‹", v -> { if (web().canGoBack()) web().goBack(); });
        button(bottom, "›", v -> { if (web().canGoForward()) web().goForward(); });
        button(bottom, "⟳", v -> web().reload());
        button(bottom, "★", v -> showBookmarks());
        tabsButton = button(bottom, "1", v -> showTabs());
        button(bottom, "⋮", v -> showMenu());
        root.addView(bottom);

        setContentView(root);

        Uri link = getIntent().getData();
        newTab(link != null ? link.toString() : HOME);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getData() != null) newTab(intent.getData().toString());
    }

    private TextView button(LinearLayout bar, String label, View.OnClickListener action) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(22);
        b.setTextColor(ACCENT);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(action);
        bar.addView(b, new LinearLayout.LayoutParams(0, dp(52), 1));
        return b;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private WebView web() {
        return tabs.get(current);
    }

    private void open(String input) {
        String text = input.trim();
        if (text.isEmpty()) return;
        String url;
        if (text.startsWith("http://") || text.startsWith("https://")) url = text;
        else if (text.contains(".") && !text.contains(" ")) url = "https://" + text;
        else url = SEARCH + Uri.encode(text);
        web().loadUrl(url);
        address.clearFocus();
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    // ---------- Вкладки ----------

    private void newTab(String url) {
        WebView view = new WebView(this);
        view.setBackgroundColor(BG);
        view.getSettings().setJavaScriptEnabled(true);
        view.getSettings().setDomStorageEnabled(true);
        view.getSettings().setBuiltInZoomControls(true);
        view.getSettings().setDisplayZoomControls(false);
        view.getSettings().setUseWideViewPort(true);
        view.getSettings().setLoadWithOverviewMode(true);
        view.getSettings().setAllowFileAccess(false);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            view.getSettings().setAlgorithmicDarkeningAllowed(true);
        }

        view.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                if (adBlock && !request.isForMainFrame() && isAd(request.getUrl().getHost())) {
                    return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) return false;
                if ("tel".equals(scheme) || "mailto".equals(scheme)
                        || "tg".equals(scheme) || "whatsapp".equals(scheme)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                    } catch (ActivityNotFoundException e) {
                        toast("Нет приложения для этой ссылки");
                    }
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String pageUrl, Bitmap icon) {
                if (v == web()) address.setText(pageUrl);
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String pageUrl, boolean reload) {
                if (v == web() && !address.hasFocus()) address.setText(pageUrl);
            }
        });

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int value) {
                if (v == web()) showProgress(value);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), PICK_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        view.setDownloadListener((fileUrl, agent, disposition, mime, length) -> {
            if (!URLUtil.isNetworkUrl(fileUrl)) {
                toast("Этот тип загрузки не поддерживается");
                return;
            }
            String name = URLUtil.guessFileName(fileUrl, disposition, mime);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(fileUrl));
            request.addRequestHeader("User-Agent", agent);
            String cookies = CookieManager.getInstance().getCookie(fileUrl);
            if (cookies != null) request.addRequestHeader("Cookie", cookies);
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            toast("Загрузка: " + name);
        });

        tabs.add(view);
        switchTo(tabs.size() - 1);
        view.loadUrl(url);
    }

    private void switchTo(int index) {
        current = index;
        container.removeAllViews();
        container.addView(web(), new FrameLayout.LayoutParams(-1, -1));
        address.clearFocus();
        address.setText(web().getUrl() == null ? "" : web().getUrl());
        tabsButton.setText("[" + tabs.size() + "]");
        showProgress(web().getProgress());
    }

    private void showProgress(int value) {
        progress.setProgress(value);
        progress.setVisibility(value > 0 && value < 100 ? View.VISIBLE : View.INVISIBLE);
    }

    private void closeTab(int index) {
        WebView closed = tabs.remove(index);
        container.removeView(closed);
        closed.destroy();
        if (tabs.isEmpty()) {
            current = 0;
            newTab(HOME);
        } else {
            if (current > index || current >= tabs.size()) current--;
            switchTo(current);
        }
    }

    private void showTabs() {
        String[] names = new String[tabs.size()];
        for (int i = 0; i < names.length; i++) {
            String title = tabs.get(i).getTitle();
            names[i] = (i == current ? "● " : "") + (title == null || title.isEmpty() ? "Новая вкладка" : title);
        }
        new AlertDialog.Builder(this)
                .setTitle("Вкладки")
                .setItems(names, (d, i) -> switchTo(i))
                .setPositiveButton("Новая", (d, w) -> newTab(HOME))
                .setNegativeButton("Закрыть текущую", (d, w) -> closeTab(current))
                .show();
    }

    // ---------- Закладки ----------

    private JSONArray bookmarks() {
        try {
            return new JSONArray(prefs.getString("bookmarks", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void save(JSONArray list) {
        prefs.edit().putString("bookmarks", list.toString()).apply();
    }

    private void addBookmark() {
        String url = web().getUrl();
        if (url == null) return;
        JSONArray list = bookmarks();
        for (int i = 0; i < list.length(); i++) {
            if (url.equals(list.optJSONObject(i).optString("url"))) {
                toast("Уже в закладках");
                return;
            }
        }
        try {
            list.put(new JSONObject().put("title", web().getTitle()).put("url", url));
            save(list);
            toast("Добавлено в закладки");
        } catch (JSONException e) {
            toast("Не удалось сохранить");
        }
    }

    private void showBookmarks() {
        JSONArray list = bookmarks();
        String[] names = new String[list.length()];
        for (int i = 0; i < names.length; i++) {
            JSONObject item = list.optJSONObject(i);
            names[i] = item.optString("title", item.optString("url"));
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(names.length == 0 ? "Закладок пока нет" : "Закладки (долгое нажатие удаляет)")
                .setItems(names, (d, i) -> web().loadUrl(list.optJSONObject(i).optString("url")))
                .setPositiveButton("Добавить эту страницу", (d, w) -> addBookmark())
                .create();
        dialog.show();
        dialog.getListView().setOnItemLongClickListener((parent, v, position, id) -> {
            list.remove(position);
            save(list);
            dialog.dismiss();
            showBookmarks();
            return true;
        });
    }

    // ---------- Меню и блокировка ----------

    private void showMenu() {
        String[] items = {
                "Блокировка рекламы: " + (adBlock ? "вкл" : "выкл"),
                "Поделиться ссылкой",
                "Домой"
        };
        new AlertDialog.Builder(this).setItems(items, (d, i) -> {
            if (i == 0) {
                adBlock = !adBlock;
                prefs.edit().putBoolean("adBlock", adBlock).apply();
                web().reload();
            } else if (i == 1) {
                Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, web().getUrl());
                startActivity(Intent.createChooser(share, "Поделиться"));
            } else {
                web().loadUrl(HOME);
            }
        }).show();
    }

    private static boolean isAd(String host) {
        while (host != null) {
            if (BLOCKED.contains(host)) return true;
            int dot = host.indexOf('.');
            host = dot < 0 ? null : host.substring(dot + 1);
        }
        return false;
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web().canGoBack()) web().goBack();
        else if (tabs.size() > 1) closeTab(current);
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        for (WebView view : tabs) view.destroy();
        super.onDestroy();
    }
}
