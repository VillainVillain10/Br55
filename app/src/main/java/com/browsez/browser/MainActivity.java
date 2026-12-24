package com.browsez.browser;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.io.File;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * BrowseZ v3.0.0 - All-in-One Heavy Engine Browser.
 * @madebysajjan Liquid Glass UI + @iconlypro Two-Tone Icons + Monochrome Kingfisher-Z
 * + 60fps Splash Opening/Closing + Play Store Circular Ring Loader + Live Media Preview Hub.
 */
public final class MainActivity extends AppCompatActivity implements CleanSheets.Host {

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    private Prefs prefs;
    private Prefs.Palette pal;
    private BrowserStore store;
    private AdBlockEngine adBlock;
    private DownloadManagerEngine downloader;
    private MediaSniffer mediaSniffer;
    private TabManager tabManager;
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Root & Layers
    private FrameLayout rootFrame;
    private LinearLayout mainColumn;
    private FrameLayout topBarHolder;
    private LinearLayout urlBarRow;
    private PlayRingLoaderView urlRingLoader;
    private EditText urlInput;
    private ImageView shieldBtn;
    private ImageView bookmarkBtn;
    private LinearLayout findBar;
    private EditText findInput;

    private FrameLayout contentContainer;
    private SwipeRefreshLayout swipeRefresh;
    private FrameLayout webHost;
    private ScrollView homeScroll;
    private LinearLayout homeContainer;
    private TextView clipboardBanner;

    private FrameLayout bottomCapsuleHolder;
    private LinearLayout bottomCapsule;
    private ImageView navBackBtn;
    private ImageView navFwdBtn;
    private ImageView navHomeBtn;
    private PlayRingLoaderView dlRingBtn;
    private SquigglyProgressView pageSquigglyBar;
    private SquigglyProgressView dlSquigglyRibbon;
    private TextView tabCountBadge;
    private ImageView navMenuBtn;

    private TextView mediaFloatPill;
    private final java.util.concurrent.atomic.AtomicInteger pendingBlockedAds = new java.util.concurrent.atomic.AtomicInteger(0);
    private View nightTintOverlay;
    private FrameLayout fullscreenVideoHolder;
    private View customFullscreenView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private SplashMorphView splashView;

    // File upload & SAF folder launchers
    private ValueCallback<Uri[]> fileUploadCallback;
    private ActivityResultLauncher<Intent> filePickerLauncher;
    private ActivityResultLauncher<Intent> folderPickerLauncher;

    // TTS & Edge Swipe state
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsSpeaking = false;
    private float swipeDownX = 0f;
    private float swipeDownY = 0f;
    private boolean edgeSwipingLeft = false;
    private boolean edgeSwipingRight = false;
    private int insetTop = 0;
    private int insetBottom = 0;
    private boolean isExiting = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DownloadNotificationHelper.ensureChannels(this);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 4401);
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        prefs = new Prefs(this);
        store = new BrowserStore(prefs.raw());
        adBlock = new AdBlockEngine(this, prefs.raw(), bgExecutor);
        downloader = DownloadManagerEngine.get(this);
        mediaSniffer = new MediaSniffer();
        pal = prefs.getPalette(false);

        registerActivityLaunchers();

        tabManager = new TabManager(tab -> createConfiguredWebView(tab));
        tabManager.createTab(false, prefs.isDesktopDefault(), true);

        buildUi();
        applyThemeAndInsets();
        setupListeners();

        // Handle external VIEW intent or restore remembered session tabs
        String startUrl = extractIntentUrl(getIntent());
        if (startUrl != null) {
            onOpenUrl(startUrl, false, false);
        } else {
            java.util.List<String> restored = prefs.consumeSavedSessionTabs();
            if (!restored.isEmpty()) {
                for (int i = 0; i < restored.size(); i++) {
                    onOpenUrl(restored.get(i), i > 0, false);
                }
                onShowToast("Restored " + restored.size() + " saved tab(s)");
            } else {
                showHomeView(true);
            }
        }

        // Play custom 60fps Opening Animation on cold start
        if (savedInstanceState == null && !MotionEngine.isReduced(this, prefs)) {
            splashView.playOpening(null);
        } else {
            splashView.setVisibility(View.GONE);
        }
    }

    private void registerActivityLaunchers() {
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (fileUploadCallback == null) return;
                    Uri[] uris = null;
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        if (data.getClipData() != null) {
                            int count = data.getClipData().getItemCount();
                            uris = new Uri[count];
                            for (int i = 0; i < count; i++) {
                                uris[i] = data.getClipData().getItemAt(i).getUri();
                            }
                        } else if (data.getData() != null) {
                            uris = new Uri[]{data.getData()};
                        }
                    }
                    fileUploadCallback.onReceiveValue(uris);
                    fileUploadCallback = null;
                });

        folderPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                        Uri treeUri = result.getData().getData();
                        try {
                            getContentResolver().takePersistableUriPermission(
                                    treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                            prefs.setCustomDownloadFolder(treeUri.toString(), treeUri.getLastPathSegment());
                            onShowToast("Download folder updated");
                        } catch (Exception e) {
                            onShowToast("Could not set folder");
                        }
                    }
                });
    }

    private void buildUi() {
        rootFrame = new FrameLayout(this);

        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(mainColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1. Top Frosted Pill URL Bar
        topBarHolder = new FrameLayout(this);
        urlBarRow = new LinearLayout(this);
        urlBarRow.setOrientation(LinearLayout.HORIZONTAL);
        urlBarRow.setGravity(Gravity.CENTER_VERTICAL);
        urlBarRow.setPadding(UiDrawables.dp(this, 8), UiDrawables.dp(this, 4), UiDrawables.dp(this, 8), UiDrawables.dp(this, 4));

        // Google Play Store Circular Ring Loader inside URL pill!
        urlRingLoader = new PlayRingLoaderView(this);
        urlRingLoader.setIconRes(R.drawable.ic_refresh);
        urlRingLoader.setOnClickListener(v -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null) {
                if (t.isLoading) t.webView.stopLoading();
                else t.webView.reload();
            }
        });
        urlBarRow.addView(urlRingLoader, new LinearLayout.LayoutParams(UiDrawables.dp(this, 36), UiDrawables.dp(this, 36)));

        urlInput = new EditText(this);
        urlInput.setHint(R.string.search_hint);
        urlInput.setSingleLine(true);
        urlInput.setBackground(null);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlInput.setPadding(UiDrawables.dp(this, 8), UiDrawables.dp(this, 6), UiDrawables.dp(this, 6), UiDrawables.dp(this, 6));
        urlInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                submitAddress(urlInput.getText().toString());
                return true;
            }
            return false;
        });
        urlInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                TabManager.BrowserTab t = tabManager.getActiveTab();
                if (t != null && !t.isHome()) {
                    urlInput.setText(t.url);
                    urlInput.selectAll();
                }
                checkClipboardBanner();
            }
        });
        urlBarRow.addView(urlInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        shieldBtn = UiDrawables.makeIconBtn(this, R.drawable.ic_shield, pal.accent, 34, 7, "Ad Shield");
        shieldBtn.setOnClickListener(v -> CleanSheets.showShieldSheet(this, this));
        urlBarRow.addView(shieldBtn);

        bookmarkBtn = UiDrawables.makeIconBtn(this, R.drawable.ic_star_outline, pal.textSecondary, 34, 7, "Bookmark");
        bookmarkBtn.setOnClickListener(v -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t == null || t.isHome()) {
                CleanSheets.showBookmarksSheet(this, this);
                return;
            }
            boolean saved = store.toggleBookmark(t.title, t.url);
            updateBookmarkIcon();
            onShowToast(saved ? "Bookmarked" : "Bookmark removed");
        });
        urlBarRow.addView(bookmarkBtn);

        FrameLayout.LayoutParams urlLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiDrawables.dp(this, 46));
        urlLp.setMargins(UiDrawables.dp(this, 14), UiDrawables.dp(this, 8), UiDrawables.dp(this, 14), UiDrawables.dp(this, 6));
        topBarHolder.addView(urlBarRow, urlLp);
        mainColumn.addView(topBarHolder);

        // Find-in-page bar (hidden by default)
        findBar = new LinearLayout(this);
        findBar.setOrientation(LinearLayout.HORIZONTAL);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setVisibility(View.GONE);
        findBar.setPadding(UiDrawables.dp(this, 14), UiDrawables.dp(this, 4), UiDrawables.dp(this, 14), UiDrawables.dp(this, 6));
        findInput = new EditText(this);
        findInput.setHint("Find in page...");
        findInput.setSingleLine(true);
        findInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        findInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        findInput.setOnEditorActionListener((v, a, e) -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null) t.webView.findAllAsync(findInput.getText().toString());
            return true;
        });
        ImageView findNext = UiDrawables.makeIconBtn(this, R.drawable.ic_arrow_down, pal.textPrimary, 34, 7, "Next");
        findNext.setOnClickListener(v -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null) t.webView.findNext(true);
        });
        ImageView findClose = UiDrawables.makeIconBtn(this, R.drawable.ic_close, pal.textSecondary, 34, 7, "Close");
        findClose.setOnClickListener(v -> {
            findBar.setVisibility(View.GONE);
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null) t.webView.clearMatches();
        });
        findBar.addView(findInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        findBar.addView(findNext);
        findBar.addView(findClose);
        mainColumn.addView(findBar);

        // 2. Content Container (WebView + SwipeRefresh + @madebysajjan Glass Home)
        contentContainer = new FrameLayout(this);
        swipeRefresh = new SwipeRefreshLayout(this);
        swipeRefresh.setOnRefreshListener(() -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null && !t.isHome()) {
                t.webView.reload();
            } else {
                swipeRefresh.setRefreshing(false);
            }
        });
        webHost = new FrameLayout(this);
        swipeRefresh.addView(webHost, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentContainer.addView(swipeRefresh, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // @madebysajjan Glass Home Screen
        homeScroll = new ScrollView(this);
        homeScroll.setVerticalScrollBarEnabled(false);
        homeContainer = new LinearLayout(this);
        homeContainer.setOrientation(LinearLayout.VERTICAL);
        homeContainer.setPadding(UiDrawables.dp(this, 20), UiDrawables.dp(this, 36), UiDrawables.dp(this, 20), UiDrawables.dp(this, 100));
        homeScroll.addView(homeContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contentContainer.addView(homeScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating Glass Media Pill (bottom-right above capsule bar)
        mediaFloatPill = UiDrawables.makeChip(this, "Media", pal.pillBg, pal.accent, pal.accent);
        mediaFloatPill.setElevation(UiDrawables.dp(this, 8));
        mediaFloatPill.setVisibility(View.GONE);
        mediaFloatPill.setOnClickListener(v -> CleanSheets.showMediaPreviewSheet(this, this, MediaSniffer.TYPE_VIDEO));
        FrameLayout.LayoutParams mpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        mpLp.setMargins(0, 0, UiDrawables.dp(this, 18), UiDrawables.dp(this, 88));
        contentContainer.addView(mediaFloatPill, mpLp);

        // Top Squiggly / Wavy Page-Loading Bar (Android Media-Player style)
        pageSquigglyBar = new SquigglyProgressView(this);
        pageSquigglyBar.setCompactMode(true);
        pageSquigglyBar.setVisibility(View.GONE);
        mainColumn.addView(pageSquigglyBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiDrawables.dp(this, 8)));

        mainColumn.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Live Squiggly Horizontal Download Ribbon right above Bottom Bar
        dlSquigglyRibbon = new SquigglyProgressView(this);
        dlSquigglyRibbon.setCompactMode(true);
        dlSquigglyRibbon.setVisibility(View.GONE);
        mainColumn.addView(dlSquigglyRibbon, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiDrawables.dp(this, 10)));

        // 3. Detached Floating Capsule Bottom Navigation Bar (@madebysajjan style)
        bottomCapsuleHolder = new FrameLayout(this);
        bottomCapsule = new LinearLayout(this);
        bottomCapsule.setOrientation(LinearLayout.HORIZONTAL);
        bottomCapsule.setGravity(Gravity.CENTER_VERTICAL);
        bottomCapsule.setElevation(UiDrawables.dp(this, 10));
        bottomCapsule.setPadding(UiDrawables.dp(this, 10), UiDrawables.dp(this, 4), UiDrawables.dp(this, 10), UiDrawables.dp(this, 4));

        navBackBtn = makeNavIcon(R.drawable.ic_back, "Back", v -> {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null && t.webView != null && t.webView.canGoBack()) {
                t.webView.goBack();
            } else {
                showHomeView(true);
            }
        });
        // v3.7.0 5-Button Bottom Capsule: [< Back | ↓ Downloads (Tap: Sheet, Long-Press: Full) | ☰ Swipe Menu | [N] Tabs | ⌂ Home]
        dlRingBtn = new PlayRingLoaderView(this);
        dlRingBtn.setIconRes(R.drawable.ic_download);
        dlRingBtn.setContentDescription("Downloads");
        dlRingBtn.setOnClickListener(v -> {
            v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            CleanSheets.showDownloadsSheet(this, this, false);
        });
        dlRingBtn.setOnLongClickListener(v -> {
            CleanSheets.showDownloadsSheet(this, this, true);
            return true;
        });

        navMenuBtn = makeNavIcon(R.drawable.ic_menu, "Quick Menu", v -> {
            v.animate().rotationBy(90f).scaleX(0.88f).scaleY(0.88f).setDuration(110).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            CleanSheets.showMenuSheet(this, this);
        });
        navFwdBtn = navMenuBtn;

        // Rounded-square Tab Counter Badge
        FrameLayout tabBadgeWrap = new FrameLayout(this);
        tabCountBadge = UiDrawables.makeLabel(this, "1", 12f, pal.textPrimary, true);
        tabCountBadge.setGravity(Gravity.CENTER);
        int badgePx = UiDrawables.dp(this, 24);
        tabBadgeWrap.addView(tabCountBadge, new FrameLayout.LayoutParams(badgePx, badgePx, Gravity.CENTER));
        tabBadgeWrap.setOnClickListener(v -> CleanSheets.showTabsSheet(this, this));
        tabBadgeWrap.setOnLongClickListener(v -> {
            onOpenUrl("", true, false);
            onShowToast("New tab opened");
            return true;
        });

        navHomeBtn = makeNavIcon(R.drawable.ic_home, "Home", v -> showHomeView(true));

        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(0, UiDrawables.dp(this, 46), 1f);
        bottomCapsule.addView(navBackBtn, navLp);
        bottomCapsule.addView(dlRingBtn, navLp);
        bottomCapsule.addView(navMenuBtn, navLp);
        bottomCapsule.addView(tabBadgeWrap, navLp);
        bottomCapsule.addView(navHomeBtn, navLp);

        FrameLayout.LayoutParams capLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiDrawables.dp(this, 54));
        capLp.setMargins(UiDrawables.dp(this, 16), UiDrawables.dp(this, 6), UiDrawables.dp(this, 16), UiDrawables.dp(this, 10));
        bottomCapsuleHolder.addView(bottomCapsule, capLp);
        mainColumn.addView(bottomCapsuleHolder);

        // Warm Night Tint overlay (non-touchable)
        nightTintOverlay = new View(this);
        nightTintOverlay.setBackgroundColor(Color.argb(46, 255, 160, 48));
        nightTintOverlay.setVisibility(prefs.isWarmNightTint() ? View.VISIBLE : View.GONE);
        rootFrame.addView(nightTintOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Fullscreen Video Holder
        fullscreenVideoHolder = new FrameLayout(this);
        fullscreenVideoHolder.setBackgroundColor(Color.BLACK);
        fullscreenVideoHolder.setVisibility(View.GONE);
        rootFrame.addView(fullscreenVideoHolder, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 60fps Opening/Closing Splash Morph Overlay
        splashView = new SplashMorphView(this);
        rootFrame.addView(splashView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(rootFrame);

        // Fix #1: Proper Android WindowInsets for Status Bar & Bottom Gesture Bar!
        ViewCompat.setOnApplyWindowInsetsListener(rootFrame, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            insetTop = sys.top;
            insetBottom = sys.bottom;
            applyBarInsets();
            return insets;
        });

        renderHomeScreen();
    }

    private ImageView makeNavIcon(int resId, String desc, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(UiDrawables.dp(this, 10), UiDrawables.dp(this, 10), UiDrawables.dp(this, 10), UiDrawables.dp(this, 10));
        iv.setContentDescription(desc);
        iv.setClickable(true);
        iv.setFocusable(true);
        iv.setOnClickListener(l);
        return iv;
    }

    private void applyBarInsets() {
        topBarHolder.setPadding(0, insetTop, 0, 0);
        bottomCapsuleHolder.setPadding(0, 0, 0, insetBottom);
    }

    private void applyThemeAndInsets() {
        TabManager.BrowserTab active = tabManager.getActiveTab();
        boolean burn = active != null && active.isBurn;
        applyIncognitoWindowSecurity(burn);
        pal = prefs.getPalette(burn);
        applyDeviceOptimization();

        rootFrame.setBackgroundColor(pal.bg);
        homeScroll.setBackgroundColor(pal.bg);
        urlBarRow.setBackground(UiDrawables.roundRect(pal.pillBg, UiDrawables.dp(this, 24), UiDrawables.dp(this, 1), pal.border));
        urlInput.setTextColor(pal.textPrimary);
        urlInput.setHintTextColor(pal.textSecondary);
        urlRingLoader.setColors(pal.textPrimary, pal.accent, UiDrawables.withAlpha(pal.textSecondary, 48));
        shieldBtn.setColorFilter(prefs.isAdBlockEnabled() ? pal.ok : pal.textSecondary);
        updateBookmarkIcon();

        findBar.setBackgroundColor(pal.surface);
        findInput.setTextColor(pal.textPrimary);
        findInput.setHintTextColor(pal.textSecondary);

        bottomCapsule.setBackground(UiDrawables.roundRect(pal.pillBg, UiDrawables.dp(this, 28), UiDrawables.dp(this, 1), pal.border));
        navBackBtn.setColorFilter(pal.textPrimary);
        navFwdBtn.setColorFilter(pal.textPrimary);
        navHomeBtn.setColorFilter(pal.accent);
        navMenuBtn.setColorFilter(pal.textPrimary);
        dlRingBtn.setColors(pal.textPrimary, pal.accent, UiDrawables.withAlpha(pal.textSecondary, 48));
        tabCountBadge.setTextColor(pal.textPrimary);
        tabCountBadge.setBackground(UiDrawables.roundRect(Color.TRANSPARENT, UiDrawables.dp(this, 7), UiDrawables.dp(this, 2), pal.textPrimary));

        swipeRefresh.setColorSchemeColors(pal.accent, pal.accentEnd);
        swipeRefresh.setProgressBackgroundColorSchemeColor(pal.surfaceElevated);
        nightTintOverlay.setVisibility(prefs.isWarmNightTint() ? View.VISIBLE : View.GONE);

        // Status/Nav bar icon contrast
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsControllerCompat wic = WindowCompat.getInsetsController(w, rootFrame);
        if (wic != null) {
            wic.setAppearanceLightStatusBars(pal.isLight);
            wic.setAppearanceLightNavigationBars(pal.isLight);
        }

        // Bottom / Top capsule bar placement
        mainColumn.removeView(topBarHolder);
        mainColumn.removeView(bottomCapsuleHolder);
        if (prefs.isBottomBar()) {
            mainColumn.addView(topBarHolder, 0);
            mainColumn.addView(bottomCapsuleHolder);
        } else {
            mainColumn.addView(topBarHolder, 0);
            mainColumn.addView(bottomCapsuleHolder, 1);
        }
        applyBarInsets();
        renderHomeScreen();
    }

    private void renderHomeScreen() {
        homeContainer.removeAllViews();

        // Hero Wordmark (clean @madebysajjan aesthetic)
        TextView brand = UiDrawables.makeLabel(this, "BrowseZ", 32f, pal.textPrimary, true);
        brand.setGravity(Gravity.CENTER);
        brand.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = UiDrawables.dp(this, 20);
        homeContainer.addView(brand, brLp);

        // @madebysajjan Soft Aurora Glow + Frosted Glass Pill Search Bar
        FrameLayout auroraWrap = new FrameLayout(this);
        auroraWrap.setBackground(UiDrawables.auroraGlowPill(this, pal.isLight));
        int padGlow = UiDrawables.dp(this, 2.5f);
        auroraWrap.setPadding(padGlow, padGlow, padGlow, padGlow);

        LinearLayout heroSearch = new LinearLayout(this);
        heroSearch.setOrientation(LinearLayout.HORIZONTAL);
        heroSearch.setGravity(Gravity.CENTER_VERTICAL);
        heroSearch.setBackground(UiDrawables.roundRect(pal.surface, UiDrawables.dp(this, 30), UiDrawables.dp(this, 1), pal.border));
        heroSearch.setPadding(UiDrawables.dp(this, 16), UiDrawables.dp(this, 13), UiDrawables.dp(this, 14), UiDrawables.dp(this, 13));

        ImageView sIc = new ImageView(this);
        sIc.setImageResource(R.drawable.ic_search);
        sIc.setColorFilter(pal.accent);
        heroSearch.addView(sIc, new LinearLayout.LayoutParams(UiDrawables.dp(this, 20), UiDrawables.dp(this, 20)));

        EditText homeSearchInput = new EditText(this);
        homeSearchInput.setHint("Search with " + Prefs.searchLabel(prefs.getSearchEngine()) + " or enter URL");
        homeSearchInput.setHintTextColor(pal.textSecondary);
        homeSearchInput.setTextColor(pal.textPrimary);
        homeSearchInput.setTextSize(14f);
        homeSearchInput.setSingleLine(true);
        homeSearchInput.setBackground(null);
        homeSearchInput.setPadding(0, 0, 0, 0);
        homeSearchInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        homeSearchInput.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN)) {
                String q = homeSearchInput.getText().toString().trim();
                if (!q.isEmpty()) {
                    hideKeyboard(homeSearchInput);
                    submitAddress(q);
                }
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        shLp.leftMargin = UiDrawables.dp(this, 10);
        shLp.rightMargin = UiDrawables.dp(this, 6);
        heroSearch.addView(homeSearchInput, shLp);

        sIc.setOnClickListener(v -> {
            String q = homeSearchInput.getText().toString().trim();
            if (!q.isEmpty()) {
                hideKeyboard(homeSearchInput);
                submitAddress(q);
            } else {
                homeSearchInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(homeSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        });

        // Single Ad Shield icon inside Hero Search Pill (green ON / grey OFF)
        ImageView homeShieldBtn = UiDrawables.makeIconBtn(this, R.drawable.ic_shield,
                prefs.isAdBlockEnabled() ? pal.ok : pal.textSecondary, 30, 5, "Ad Shield");
        homeShieldBtn.setOnClickListener(v -> CleanSheets.showShieldSheet(this, this));
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(UiDrawables.dp(this, 30), UiDrawables.dp(this, 30));
        hsLp.rightMargin = UiDrawables.dp(this, 6);
        heroSearch.addView(homeShieldBtn, hsLp);

        // Quick Search Engine Switcher pill inside Hero Search Bar
        TextView engChip = UiDrawables.makeChip(this, Prefs.searchLabel(prefs.getSearchEngine()), pal.accentSoft, pal.accent, 0);
        engChip.setOnClickListener(v -> {
            String cur = prefs.getSearchEngine();
            int nextIdx = 0;
            for (int i = 0; i < Prefs.SEARCH_IDS.length; i++) {
                if (Prefs.SEARCH_IDS[i].equals(cur)) {
                    nextIdx = (i + 1) % Prefs.SEARCH_IDS.length;
                    break;
                }
            }
            prefs.setSearchEngine(Prefs.SEARCH_IDS[nextIdx]);
            renderHomeScreen();
        });
        heroSearch.addView(engChip);

        heroSearch.setOnClickListener(v -> {
            homeSearchInput.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(homeSearchInput, InputMethodManager.SHOW_IMPLICIT);
        });
        auroraWrap.addView(heroSearch, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams awLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        awLp.bottomMargin = UiDrawables.dp(this, 14);
        homeContainer.addView(auroraWrap, awLp);

        // Smart Clipboard URL Banner (UC Feature)
        clipboardBanner = UiDrawables.makeChip(this, "", pal.accentSoft, pal.accent, pal.accent);
        clipboardBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbLp.bottomMargin = UiDrawables.dp(this, 12);
        homeContainer.addView(clipboardBanner, cbLp);
        checkClipboardBanner();

        // Zero-Duplicate Home: Search + Single Shield + Clipboard Banner + Speed Dial

        // Clean Speed Dial Grid (Editable, Zero News Feed Spam)
        GridLayout sdGrid = new GridLayout(this);
        sdGrid.setColumnCount(4);
        List<BrowserStore.Entry> dials = store.getSpeedDial();
        for (final BrowserStore.Entry entry : dials) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(UiDrawables.dp(this, 6), UiDrawables.dp(this, 10), UiDrawables.dp(this, 6), UiDrawables.dp(this, 10));

            String letter = (entry.title != null && !entry.title.isEmpty())
                    ? entry.title.substring(0, 1).toUpperCase(Locale.US) : "W";
            TextView iconBubble = UiDrawables.makeLabel(this, letter, 18f, pal.accent, true);
            iconBubble.setGravity(Gravity.CENTER);
            iconBubble.setBackground(UiDrawables.rippleRound(this, pal.surfaceElevated, 18f, pal.border, pal.isLight));
            tile.addView(iconBubble, new LinearLayout.LayoutParams(UiDrawables.dp(this, 52), UiDrawables.dp(this, 52)));

            TextView lbl = UiDrawables.makeLabel(this, entry.title, 11.5f, pal.textSecondary, false);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setPadding(0, UiDrawables.dp(this, 6), 0, 0);
            tile.addView(lbl);

            tile.setOnClickListener(v -> onOpenUrl(entry.url, false, false));
            tile.setOnLongClickListener(v -> {
                store.removeSpeedDial(entry.id);
                renderHomeScreen();
                onShowToast("Removed " + entry.title);
                return true;
            });

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(UiDrawables.dp(this, 4), UiDrawables.dp(this, 4), UiDrawables.dp(this, 4), UiDrawables.dp(this, 8));
            sdGrid.addView(tile, glp);
        }
        homeContainer.addView(sdGrid);
    }

    private void addHomeChip(LinearLayout parent, String text, Runnable action) {
        TextView chip = UiDrawables.makeChip(this, text, pal.surfaceElevated, pal.textPrimary, pal.border);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiDrawables.dp(this, 8);
        chip.setOnClickListener(v -> action.run());
        parent.addView(chip, lp);
    }

    private void checkClipboardBanner() {
        if (clipboardBanner == null || !prefs.isClipboardAutoGrab()) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0) {
                    CharSequence cs = cd.getItemAt(0).getText();
                    if (cs != null) {
                        final String txt = cs.toString().trim();
                        if (txt.startsWith("http://") || txt.startsWith("https://")) {
                            String shortUrl = txt.length() > 42 ? txt.substring(0, 39) + "..." : txt;
                            clipboardBanner.setText("Open copied link: " + shortUrl);
                            clipboardBanner.setVisibility(View.VISIBLE);
                            clipboardBanner.setOnClickListener(v -> {
                                clipboardBanner.setVisibility(View.GONE);
                                onOpenUrl(txt, false, false);
                            });
                            return;
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
        clipboardBanner.setVisibility(View.GONE);
    }

    private void setupListeners() {
        mediaSniffer.setListener((v, a, im) -> {
            int total = v + a + im;
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (total > 0 && t != null && !t.isHome()) {
                String label = v > 0 ? ("Video • " + v + (im > 0 ? " | Img • " + im : ""))
                        : (a > 0 ? ("Audio • " + a) : ("Images • " + im));
                mediaFloatPill.setText(label);
                mediaFloatPill.setVisibility(View.VISIBLE);
            } else {
                mediaFloatPill.setVisibility(View.GONE);
            }
        });

        downloader.setListener(new DownloadManagerEngine.Listener() {
            @Override public void onTransfersChanged() { mainHandler.post(MainActivity.this::syncDownloadRing); }
            @Override public void onSniffedMediaChanged() { }
        });
    }

    private void syncDownloadRing() {
        int pct = downloader.getActiveProgressPercent();
        if (dlSquigglyRibbon != null) {
            dlSquigglyRibbon.reset();
            dlSquigglyRibbon.setVisibility(View.GONE);
        }
        if (pct < 0) {
            if (dlRingBtn.getLoaderState() == PlayRingLoaderView.STATE_PROGRESS
                    || dlRingBtn.getLoaderState() == PlayRingLoaderView.STATE_PENDING) {
                dlRingBtn.setComplete();
            } else {
                dlRingBtn.setIdle();
            }
        } else if (pct <= 2) {
            dlRingBtn.setPending();
        } else {
            dlRingBtn.setProgress(pct);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createConfiguredWebView(final TabManager.BrowserTab tab) {
        final WebView wv = new WebView(this);
        WebSettings ws = wv.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setSupportMultipleWindows(true); // Fix #2: target="_blank"
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setMediaPlaybackRequiresUserGesture(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        ws.setLoadsImagesAutomatically(!prefs.isNoImagesMode());
        ws.setTextZoom(prefs.getTextZoom());
        if (tab.desktopMode) ws.setUserAgentString(DESKTOP_UA);

        CookieManager.getInstance().setAcceptCookie(!tab.isBurn);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !prefs.isBlock3pCookies() && !tab.isBurn);

        // Native WebView Long-Press Context Engine (Link, Image, Image+Link + Link Text)
        wv.setOnLongClickListener(v -> {
            WebView.HitTestResult hit = wv.getHitTestResult();
            if (hit == null) return false;
            int type = hit.getType();
            String extra = hit.getExtra();
            if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE && extra != null && !extra.isEmpty()) {
                Handler hrefHandler = new Handler(Looper.getMainLooper()) {
                    @Override
                    public void handleMessage(Message msg) {
                        android.os.Bundle data = msg.getData();
                        String href = (data != null && data.getString("url") != null) ? data.getString("url") : extra;
                        String title = data != null ? data.getString("title") : null;
                        CleanSheets.showLongPressMenu(MainActivity.this, MainActivity.this, href, null, title);
                    }
                };
                wv.requestFocusNodeHref(hrefHandler.obtainMessage());
                return true;
            }
            if (type == WebView.HitTestResult.IMAGE_TYPE && extra != null && !extra.isEmpty()) {
                CleanSheets.showLongPressMenu(this, this, null, extra, null);
                return true;
            }
            if (type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                Handler hrefHandler = new Handler(Looper.getMainLooper()) {
                    @Override
                    public void handleMessage(Message msg) {
                        android.os.Bundle data = msg.getData();
                        String href = data != null ? data.getString("url") : null;
                        String src = data != null ? data.getString("src") : extra;
                        String title = data != null ? data.getString("title") : null;
                        CleanSheets.showLongPressMenu(MainActivity.this, MainActivity.this, href, src != null ? src : extra, title);
                    }
                };
                wv.requestFocusNodeHref(hrefHandler.obtainMessage());
                return true;
            }
            return false;
        });

        wv.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            String ref = getCurrentUrl();
            CleanSheets.showDownloadConfirmDialog(this, this, url, "", mimetype, userAgent, ref);
        });

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String url = uri.toString();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);

                if ("http".equals(scheme) || "https".equals(scheme)) {
                    if (prefs.isAdBlockEnabled() && adBlock.isAdHost(url)
                            && !adBlock.isSiteWhitelisted(AdBlockEngine.extractHostFast(tab.url))) {
                        pendingBlockedAds.incrementAndGet();
                        return true;
                    }
                    if (AdBlockEngine.isExternalAppScheme(url)) {
                        if (prefs.isAskExternalApp()) {
                            promptExternalAppPermission(url, null);
                            return true;
                        }
                        if (prefs.isBlockAppRedirects()) {
                            pendingBlockedAds.incrementAndGet();
                            onShowToast("Blocked external app redirect");
                            return true;
                        }
                    }
                    if (prefs.isCleanTrackingUrls()) {
                        String cleaned = AdBlockEngine.stripTrackingParams(url);
                        if (!cleaned.equals(url)) {
                            view.loadUrl(cleaned);
                            return true;
                        }
                    }
                    return false;
                }
                // Strict External App Permission Guard (intent://, market://, tg://, whatsapp://, etc.)
                try {
                    Intent intent;
                    String fallbackUrl = null;
                    if ("intent".equals(scheme)) {
                        intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                        fallbackUrl = intent.getStringExtra("browser_fallback_url");
                        if (intent.resolveActivity(getPackageManager()) == null && fallbackUrl != null && fallbackUrl.startsWith("http")) {
                            view.loadUrl(fallbackUrl);
                            return true;
                        }
                    } else {
                        intent = new Intent(Intent.ACTION_VIEW, uri);
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    final Intent safeExt = PrivacySecurityHelper.sanitizeExternalIntent(intent);
                    if (safeExt == null) return true;
                    if (prefs.isAskExternalApp()) {
                        promptExternalAppPermission(url, safeExt);
                    } else if (prefs.isBlockAppRedirects() && AdBlockEngine.isExternalAppScheme(url)) {
                        pendingBlockedAds.incrementAndGet();
                        onShowToast("Blocked external app redirect");
                    } else {
                        startActivity(safeExt);
                    }
                    return true;
                } catch (Exception ignored) {
                    return true;
                }
            }

            @Nullable
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return super.shouldInterceptRequest(view, request);
                String reqUrl = uri.toString();
                String pageHost = AdBlockEngine.extractHostFast(tab.url);

                // Built-in Ad & Tracker Shield (batched counter for zero IO/thermal overhead)
                if (prefs.isAdBlockEnabled() && adBlock.shouldBlock(reqUrl, pageHost, request.isForMainFrame())) {
                    tab.blockedOnPage++;
                    pendingBlockedAds.incrementAndGet();
                    return AdBlockEngine.emptyBlockedResponse();
                }

                // Live Media Sniffer (Video / Audio / Image)
                if (tab == tabManager.getActiveTab()) {
                    String ck = "";
                    try { ck = CookieManager.getInstance().getCookie(tab.url); } catch (Exception ignored) { }
                    mediaSniffer.inspectNetworkUrl(reqUrl, tab.url, ck);
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tab.url = url;
                tab.isLoading = true;
                String pHost = AdBlockEngine.extractHostFast(url);
                try { view.getSettings().setJavaScriptEnabled(prefs.isJsEnabledForHost(pHost)); } catch (Exception ignored) { }
                tab.progress = 5;
                tab.blockedOnPage = 0;
                if (tab == tabManager.getActiveTab()) {
                    mediaSniffer.clearForNewPage();
                    urlInput.setText(url);
                    urlRingLoader.setIdle();
                    urlRingLoader.setIconRes(R.drawable.ic_close);
                    if (pageSquigglyBar != null) {
                        pageSquigglyBar.setVisibility(View.VISIBLE);
                        pageSquigglyBar.setProgressPercent(12, true);
                    }
                    updateBookmarkIcon();
                }
            }

            @Override
            public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler, android.net.http.SslError error) {
                if (handler != null) handler.cancel();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                tab.url = url;
                tab.title = view.getTitle();
                tab.isLoading = false;
                tab.progress = 100;
                swipeRefresh.setRefreshing(false);
                if (!tab.isBurn && !prefs.isPauseHistory() && url != null && url.startsWith("http")) {
                    store.addHistory(tab.title, url);
                }
                flushBlockedAds();
                if (!isFinishing() && !isDestroyed() && tab == tabManager.getActiveTab()) {
                    urlRingLoader.setIdle();
                    urlRingLoader.setIconRes(R.drawable.ic_refresh);
                    if (pageSquigglyBar != null) {
                        pageSquigglyBar.setProgressPercent(100, false);
                        mainHandler.postDelayed(() -> {
                            if (pageSquigglyBar != null && !tab.isLoading) {
                                pageSquigglyBar.reset();
                                pageSquigglyBar.setVisibility(View.GONE);
                            }
                        }, 280);
                    }
                    updateBookmarkIcon();
                    injectPageEnhancements(view, url);
                    // Trigger live DOM scan for images, <video>, and <audio>
                    if (url != null && url.startsWith("http")) {
                        final String pageUrl = url;
                        String cookieTmp = "";
                        try { cookieTmp = CookieManager.getInstance().getCookie(url); } catch (Exception ignored) { }
                        final String ck = cookieTmp;
                        try {
                            view.evaluateJavascript(MediaSniffer.DOM_SCAN_JS,
                                    val -> mediaSniffer.ingestDomJson(val, pageUrl, ck));
                        } catch (Exception ignored) { }
                    }
                }
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                tab.progress = newProgress;
                if (tab == tabManager.getActiveTab() && !tab.isHome()) {
                    if (newProgress >= 100) {
                        urlRingLoader.setIdle();
                        urlRingLoader.setIconRes(R.drawable.ic_refresh);
                        if (pageSquigglyBar != null) {
                            pageSquigglyBar.setProgressPercent(100, false);
                            mainHandler.postDelayed(() -> {
                                if (pageSquigglyBar != null && tab.progress >= 100) {
                                    pageSquigglyBar.reset();
                                    pageSquigglyBar.setVisibility(View.GONE);
                                }
                            }, 280);
                        }
                    } else {
                        urlRingLoader.setIdle();
                        urlRingLoader.setIconRes(R.drawable.ic_close);
                        if (pageSquigglyBar != null) {
                            pageSquigglyBar.setVisibility(View.VISIBLE);
                            pageSquigglyBar.setProgressPercent(Math.max(8, newProgress), true);
                        }
                    }
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                tab.title = title;
            }

            // v3.7.0 Image / Overlay / Popunder New-Tab Redirect Blocker
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (prefs.isBlockImgPopups()) {
                    if (!isUserGesture) {
                        pendingBlockedAds.incrementAndGet();
                        onShowToast("Blocked popup redirect");
                        return false;
                    }
                    WebView.HitTestResult hit = view.getHitTestResult();
                    if (hit != null) {
                        int type = hit.getType();
                        String extra = hit.getExtra();
                        if (type == WebView.HitTestResult.IMAGE_TYPE
                                || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                                || type == WebView.HitTestResult.UNKNOWN_TYPE) {
                            if (extra == null || adBlock.isBlockedPopupRedirect(extra, tab.url)) {
                                pendingBlockedAds.incrementAndGet();
                                onShowToast("Blocked image/ad new-tab redirect");
                                return false;
                            }
                        } else if (extra != null && adBlock.isBlockedPopupRedirect(extra, tab.url)) {
                            pendingBlockedAds.incrementAndGet();
                            onShowToast("Blocked ad redirect tab");
                            return false;
                        }
                    }
                }
                TabManager.BrowserTab newTab = tabManager.createTab(tab.isBurn, prefs.isDesktopDefault(), true);
                WebView newWv = tabManager.ensureWebView(newTab);
                attachActiveWebView();
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newWv);
                resultMsg.sendToTarget();
                return true;
            }

            // Fix #2: True Landscape Fullscreen Video
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customFullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customFullscreenView = view;
                customViewCallback = callback;
                fullscreenVideoHolder.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenVideoHolder.setVisibility(View.VISIBLE);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreenVideo();
            }

            // Fix #2: Multi-file upload
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback, FileChooserParams params) {
                if (fileUploadCallback != null) fileUploadCallback.onReceiveValue(null);
                fileUploadCallback = filePathCallback;
                try {
                    Intent intent = params.createIntent();
                    filePickerLauncher.launch(intent);
                    return true;
                } catch (Exception e) {
                    fileUploadCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (callback != null) callback.invoke(origin, false, false);
                }
        });

        return wv;
    }

    private void hideFullscreenVideo() {
        if (customFullscreenView == null) return;
        fullscreenVideoHolder.removeView(customFullscreenView);
        fullscreenVideoHolder.setVisibility(View.GONE);
        customFullscreenView = null;
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private void injectPageEnhancements(WebView wv, String url) {
        StringBuilder css = new StringBuilder();
        if (prefs.isAdBlockEnabled()) css.append(AdBlockEngine.cosmeticAdCss());
        if (prefs.isBlockCookieBanners()) css.append(AdBlockEngine.cookieBannerCss());
        if (prefs.isDarkPages()) css.append(AdBlockEngine.darkReaderCss());
        String host = AdBlockEngine.extractHostFast(url);
        List<String> customRules = prefs.getElementHideRules(host);
        if (!customRules.isEmpty()) css.append(AdBlockEngine.buildCustomHideCss(customRules));
        if (prefs.isForceContextMenu(host)) {
            css.append("*{ -webkit-touch-callout:default!important; -webkit-user-select:text!important; user-select:text!important; }");
            try {
                wv.evaluateJavascript("(function(){try{window.oncontextmenu=null;document.oncontextmenu=null;document.addEventListener('contextmenu',function(e){e.stopPropagation();},true);}catch(e){}})();", null);
            } catch (Exception ignored) { }
        }
        if (css.length() > 0) {
            String escaped = css.toString().replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
            try {
                wv.evaluateJavascript("(function(){var s=document.createElement('style');s.innerHTML='"
                        + escaped + "';(document.head||document.documentElement).appendChild(s);})();", null);
            } catch (Exception ignored) { }
        }
    }

    private void attachActiveWebView() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        tabCountBadge.setText(String.valueOf(tabManager.getCount()));
        if (t == null || t.isHome()) {
            showHomeView(true);
            return;
        }
        showHomeView(false);
        WebView wv = tabManager.ensureWebView(t);
        webHost.removeAllViews();
        if (wv.getParent() instanceof ViewGroup) {
            ((ViewGroup) wv.getParent()).removeView(wv);
        }
        webHost.addView(wv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        urlInput.setText(t.url);
        updateBookmarkIcon();
    }

    private void showHomeView(boolean show) {
        if (show) {
            TabManager.BrowserTab t = tabManager.getActiveTab();
            if (t != null) t.url = TabManager.HOME_URL;
            if (topBarHolder != null) topBarHolder.setVisibility(View.GONE);
            homeScroll.setVisibility(View.VISIBLE);
            swipeRefresh.setVisibility(View.GONE);
            mediaFloatPill.setVisibility(View.GONE);
            urlInput.setText("");
            urlRingLoader.setIdle();
            if (pageSquigglyBar != null) pageSquigglyBar.setVisibility(View.GONE);
            renderHomeScreen();
        } else {
            if (topBarHolder != null) topBarHolder.setVisibility(View.VISIBLE);
            homeScroll.setVisibility(View.GONE);
            swipeRefresh.setVisibility(View.VISIBLE);
        }
        tabCountBadge.setText(String.valueOf(tabManager.getCount()));
    }

    private void submitAddress(String raw) {
        String s = raw == null ? "" : raw.trim();
        hideKeyboard();
        if (s.isEmpty()) return;
        String target;
        if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("file://")) {
            target = s;
        } else if (!s.contains(" ") && s.contains(".")) {
            target = "https://" + s;
        } else {
            target = prefs.buildSearchUrl(s);
        }
        onOpenUrl(target, false, false);
    }

    private void hideKeyboard(View v) {
        if (v == null) { hideKeyboard(); return; }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void hideKeyboard() {
        urlInput.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(urlInput.getWindowToken(), 0);
    }

    private void updateBookmarkIcon() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        boolean bm = t != null && !t.isHome() && store.isBookmarked(t.url);
        bookmarkBtn.setImageResource(bm ? R.drawable.ic_star : R.drawable.ic_star_outline);
        bookmarkBtn.setColorFilter(bm ? pal.accent : pal.textSecondary);
    }

    private static String extractIntentUrl(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            String u = intent.getData().toString();
            if (u.startsWith("http://") || u.startsWith("https://")) return u;
        }
        return null;
    }

    // BrowseZ Edge-Swipe Back/Forward
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (prefs != null && prefs.isEdgeGestures() && homeScroll.getVisibility() != View.VISIBLE) {
            int edgePx = UiDrawables.dp(this, 24);
            int w = rootFrame.getWidth();
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                swipeDownX = ev.getX();
                swipeDownY = ev.getY();
                edgeSwipingLeft = swipeDownX <= edgePx;
                edgeSwipingRight = swipeDownX >= (w - edgePx);
            } else if (ev.getAction() == MotionEvent.ACTION_UP && (edgeSwipingLeft || edgeSwipingRight)) {
                float dx = ev.getX() - swipeDownX;
                float dy = Math.abs(ev.getY() - swipeDownY);
                if (Math.abs(dx) > UiDrawables.dp(this, 64) && dy < UiDrawables.dp(this, 60)) {
                    TabManager.BrowserTab t = tabManager.getActiveTab();
                    if (t != null && t.webView != null) {
                        if (edgeSwipingLeft && dx > 0 && t.webView.canGoBack()) {
                            t.webView.goBack();
                            onShowToast("Back");
                        } else if (edgeSwipingRight && dx < 0 && t.webView.canGoForward()) {
                            t.webView.goForward();
                            onShowToast("Forward");
                        }
                    }
                }
                edgeSwipingLeft = false;
                edgeSwipingRight = false;
            }
        }
        return super.dispatchTouchEvent(ev);
    }



    @Override
    public void onBackPressed() {
        if (customFullscreenView != null) {
            hideFullscreenVideo();
            return;
        }
        if (findBar.getVisibility() == View.VISIBLE) {
            findBar.setVisibility(View.GONE);
            return;
        }
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t != null && t.webView != null && !t.isHome() && t.webView.canGoBack()) {
            t.webView.goBack();
            return;
        }
        if (t != null && !t.isHome()) {
            showHomeView(true);
            return;
        }
        onStartAppExit();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String u = extractIntentUrl(intent);
        if (u != null) onOpenUrl(u, true, false);
    }

    private void flushBlockedAds() {
        int delta = pendingBlockedAds.getAndSet(0);
        if (delta > 0) prefs.addBlockedCount(delta);
    }

    private void applyDeviceOptimization() {
        DeviceOptimizer.HardwareProfile hp = DeviceOptimizer.inspect(this, prefs);
        if (tabManager != null) {
            tabManager.setMaxLiveWebViews(hp.maxLiveWebViews);
        }
        if (pageSquigglyBar != null) {
            pageSquigglyBar.setPerformanceProfile(hp.useFlatProgress, hp.progressFrameIntervalMs);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        flushBlockedAds();
        tabManager.pauseAll(prefs.isBackgroundPlay());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyDeviceOptimization();
        tabManager.resumeActive();
        checkClipboardBanner();
        syncDownloadRing();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Exception ignored) { }
        }
        mediaSniffer.shutdown();
        tabManager.destroyAll();
        bgExecutor.shutdownNow();
        super.onDestroy();
    }

    // ==================== CleanSheets.Host IMPLEMENTATION ====================
    private void applyIncognitoWindowSecurity(boolean incognito) {
        if (incognito) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    @Override public Prefs getPrefs() { return prefs; }
    @Override public Prefs.Palette getPalette() { return pal; }
    @Override public BrowserStore getStore() { return store; }
    @Override public TabManager getTabManager() { return tabManager; }
    @Override public AdBlockEngine getAdBlock() { return adBlock; }
    @Override public DownloadManagerEngine getDownloader() { return downloader; }
    @Override public MediaSniffer getMediaSniffer() { return mediaSniffer; }

    @Override
    public String getCurrentUrl() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        return (t == null || t.isHome()) ? "" : t.url;
    }

    @Override
    public String getCurrentTitle() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        return (t == null || t.title == null) ? "BrowseZ" : t.title;
    }

    // Fix #5: Zero double-load in onOpenUrl
    @Override
    public void onOpenUrl(String url, boolean newTab, boolean isPrivate) {
        if (newTab) {
            tabManager.createTab(isPrivate, prefs.isDesktopDefault(), true);
        }
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t == null) t = tabManager.createTab(isPrivate, prefs.isDesktopDefault(), true);
        if (url == null || url.trim().isEmpty()) {
            t.url = TabManager.HOME_URL;
            applyThemeAndInsets();
            showHomeView(true);
            return;
        }
        t.url = url.trim();
        applyThemeAndInsets();
        attachActiveWebView();
        if (t.webView != null) {
            t.webView.loadUrl(t.url);
        }
    }

    @Override
    public void onThemeChanged() {
        applyThemeAndInsets();
    }

    @Override
    public void onRefreshPage() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t != null && t.webView != null && !t.isHome()) t.webView.reload();
    }

    @Override
    public void onToggleDesktop() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t == null || t.webView == null) return;
        t.desktopMode = !t.desktopMode;
        t.webView.getSettings().setUserAgentString(t.desktopMode ? DESKTOP_UA : null);
        t.webView.reload();
        onShowToast(t.desktopMode ? "Desktop Site ON" : "Mobile Site ON");
    }

    @Override
    public void onToggleDarkPages() {
        onRefreshPage();
    }

    @Override
    public void onToggleNightTint() {
        if (!prefs.isWarmNightTint()) {
            nightTintOverlay.setVisibility(View.GONE);
            return;
        }
        int warmth = prefs.raw().getInt("night_warmth", 45);
        int dimmer = prefs.raw().getInt("night_dimmer", 20);
        int alpha = Math.min(200, Math.max(15, (int) ((warmth * 1.1f) + (dimmer * 1.6f))));
        int r = Math.max(0, Math.min(255, (int) (255 * (1f - dimmer / 120f))));
        int g = Math.max(0, Math.min(255, (int) ((185 - warmth * 0.7f) * (1f - dimmer / 120f))));
        int b = Math.max(0, Math.min(255, (int) ((90 - warmth * 0.8f) * (1f - dimmer / 120f))));
        nightTintOverlay.setBackgroundColor(Color.argb(alpha, r, g, b));
        nightTintOverlay.setVisibility(View.VISIBLE);
    }

    @Override
    public void onToggleNoImages() {
        boolean block = prefs.isNoImagesMode();
        for (TabManager.BrowserTab t : tabManager.getTabs()) {
            if (t.webView != null) t.webView.getSettings().setLoadsImagesAutomatically(!block);
        }
        onRefreshPage();
        onShowToast(block ? "No-Image Data Saver ON" : "Images Restored");
    }

    @Override
    public void onToggleReaderMode() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t != null && t.webView != null && !t.isHome()) {
            t.webView.evaluateJavascript(AdBlockEngine.readerModeJs(), null);
            onShowToast("Reader Mode applied");
        }
    }

    @Override
    public void onToggleReadAloud() {
        if (ttsSpeaking && tts != null) {
            tts.stop();
            ttsSpeaking = false;
            onShowToast("Read Aloud stopped");
            return;
        }
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t == null || t.webView == null || t.isHome()) return;
        t.webView.evaluateJavascript("(document.body ? document.body.innerText.slice(0, 3500) : '')", val -> {
            if (val == null || val.length() < 4) return;
            final String text = val.replace("\\n", " ").replace("\"", "");
            if (tts == null) {
                tts = new TextToSpeech(this, status -> {
                    ttsReady = (status == TextToSpeech.SUCCESS);
                    if (ttsReady) {
                        tts.setLanguage(Locale.getDefault());
                        ttsSpeaking = true;
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "browsez_tts");
                    }
                });
            } else if (ttsReady) {
                ttsSpeaking = true;
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "browsez_tts");
            }
            onShowToast("Reading page aloud...");
        });
    }

    @Override
    public void onFindInPage() {
        findBar.setVisibility(View.VISIBLE);
        findInput.requestFocus();
    }

    @Override
    public void onSavePdf() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t == null || t.webView == null || t.isHome()) {
            onShowToast("Open a webpage first");
            return;
        }
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        if (pm != null) {
            String job = "BrowseZ_" + System.currentTimeMillis();
            PrintDocumentAdapter adapter = t.webView.createPrintDocumentAdapter(job);
            pm.print(job, adapter, new PrintAttributes.Builder().build());
        }
    }

    @Override
    public void onSaveOfflineArchive() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t == null || t.webView == null || t.isHome()) {
            onShowToast("Open a webpage first");
            return;
        }
        File dir = new File(getFilesDir(), "offline_pages");
        if (!dir.exists()) dir.mkdirs();
        String safeName = DownloadManagerEngine.sanitizeName(t.title == null ? "page" : t.title, null);
        if (!safeName.endsWith(".mht")) safeName = safeName + ".mht";
        File out = new File(dir, safeName);
        t.webView.saveWebArchive(out.getAbsolutePath(), false, path -> {
            onShowToast(path != null ? "Saved offline: " + out.getName() : "Offline save failed");
        });
    }

    @Override
    public void onOpenOfflineFile(File file) {
        if (file == null || !file.exists()) return;
        onOpenUrl("file://" + file.getAbsolutePath(), false, false);
    }

    @Override
    public void onTakeScreenshot() {
        try {
            Bitmap bmp = Bitmap.createBitmap(contentContainer.getWidth(), contentContainer.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            contentContainer.draw(c);
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "BrowseZ_" + System.currentTimeMillis() + ".png");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri != null) {
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os != null) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, os);
                    os.close();
                    onShowToast("Screenshot saved to Gallery");
                    return;
                }
            }
            onShowToast("Could not save screenshot");
        } catch (Exception e) {
            onShowToast("Screenshot failed");
        }
    }

    @Override
    public void onTranslatePage() {
        String u = getCurrentUrl();
        if (u.isEmpty() || !u.startsWith("http")) {
            onShowToast("Open a webpage to translate");
            return;
        }
        try {
            String enc = URLEncoder.encode(u, "UTF-8");
            onOpenUrl("https://translate.google.com/translate?sl=auto&tl=en&u=" + enc, false, false);
        } catch (Exception ignored) { }
    }

    @Override
    public void onAddToHomeScreen() {
        String u = getCurrentUrl();
        if (u.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ShortcutManager sm = getSystemService(ShortcutManager.class);
            if (sm != null && sm.isRequestPinShortcutSupported()) {
                Intent i = new Intent(this, MainActivity.class);
                i.setAction(Intent.ACTION_VIEW);
                i.setData(Uri.parse(u));
                ShortcutInfo info = new ShortcutInfo.Builder(this, "sc_" + System.currentTimeMillis())
                        .setShortLabel(getCurrentTitle())
                        .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                        .setIntent(i)
                        .build();
                sm.requestPinShortcut(info, null);
                return;
            }
        }
        onShowToast("Pinned shortcut not supported on this launcher");
    }

    @Override
    public void onToggleElementBlocker() {
        TabManager.BrowserTab t = tabManager.getActiveTab();
        if (t != null && t.webView != null && !t.isHome()) {
            t.webView.evaluateJavascript(AdBlockEngine.elementPickerJs(), null);
            onShowToast("Tap any banner on the page to hide it");
        }
    }

    @Override
    public void onClearSiteData() {
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        tabManager.clearCacheOnAll(true);
        store.clearHistory();
        onShowToast("Site data, cookies & history cleared");
    }

    @Override
    public void onClearCache() {
        tabManager.clearCacheOnAll(true);
        onShowToast("Browser cache cleared");
    }

    @Override
    public void onPickDownloadFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        folderPickerLauncher.launch(intent);
    }

    @Override
    public void onOpenPlayer(String url, String title, String referer, String cookie) {
        Intent i = new Intent(this, VideoPlayerActivity.class);
        i.putExtra(VideoPlayerActivity.EXTRA_URL, url);
        i.putExtra(VideoPlayerActivity.EXTRA_TITLE, title);
        startActivity(i);
    }

    @Override
    public void onSwitchTab(int index) {
        tabManager.switchTo(index);
        applyThemeAndInsets();
        attachActiveWebView();
    }

    @Override
    public void onCloseTab(int index) {
        tabManager.closeTab(index);
        if (tabManager.getCount() == 0) {
            tabManager.createTab(false, prefs.isDesktopDefault(), true);
        }
        applyThemeAndInsets();
        attachActiveWebView();
    }

    @Override
    public void onBurnAllTabs() {
        tabManager.closeAllTabs();
        CookieManager.getInstance().removeAllCookies(null);
        tabManager.createTab(false, prefs.isDesktopDefault(), true);
        applyThemeAndInsets();
        showHomeView(true);
        onShowToast("All tabs burned cleanly");
    }

    @Override
    public void onStartAppExit() {
        if (isExiting) return;
        isExiting = true;
        if (!MotionEngine.isReduced(this, prefs)) {
            splashView.playClosing(this::finish);
        } else {
            finish();
        }
    }

    @Override
    public void onShowToast(String msg) {
        if (msg != null && !msg.isEmpty()) {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onOpenUrlBackground(String url) {
        if (url == null || url.trim().isEmpty()) return;
        TabManager.BrowserTab bg = tabManager.createTab(false, prefs.isDesktopDefault(), false);
        bg.url = url.trim();
        bg.title = AdBlockEngine.extractHostFast(bg.url);
        if (bg.title == null || bg.title.isEmpty()) bg.title = "Background Tab";
        tabCountBadge.setText(String.valueOf(tabManager.getCount()));
        onShowToast("Opened in background tab");
    }

    @Override
    public void onCloneCurrentTab() {
        TabManager.BrowserTab cur = tabManager.getActiveTab();
        if (cur == null || cur.isHome() || cur.url == null || cur.url.isEmpty()) {
            onOpenUrl("", true, false);
            return;
        }
        onOpenUrl(cur.url, true, cur.isBurn);
        onShowToast("Tab cloned");
    }

    @Override
    public void onOpenClipboardLinks() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
            onShowToast("Clipboard is empty");
            return;
        }
        CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
        String text = cs == null ? "" : cs.toString();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://[^\\s\"'<>]+").matcher(text);
        java.util.List<String> urls = new java.util.ArrayList<>();
        while (m.find() && urls.size() < 10) {
            String u = m.group();
            if (!urls.contains(u)) urls.add(u);
        }
        if (urls.isEmpty()) {
            onShowToast("No http/https links found in clipboard");
            return;
        }
        for (int i = 0; i < urls.size(); i++) {
            if (i == 0) onOpenUrl(urls.get(i), true, false);
            else onOpenUrlBackground(urls.get(i));
        }
        onShowToast("Opened " + urls.size() + " link(s) from clipboard");
    }

    @Override
    public void onToggleSiteJavaScript(String host) {
        if (host == null || host.isEmpty()) { onShowToast("Open a webpage first"); return; }
        boolean next = !prefs.isJsEnabledForHost(host);
        prefs.setJsEnabledForHost(host, next);
        TabManager.BrowserTab cur = tabManager.getActiveTab();
        if (cur != null && cur.webView != null) {
            cur.webView.getSettings().setJavaScriptEnabled(next);
            cur.webView.reload();
        }
        onShowToast("JavaScript " + (next ? "enabled" : "disabled") + " for " + host);
    }

    @Override
    public void onToggleForceContextMenu(String host) {
        if (host == null || host.isEmpty()) { onShowToast("Open a webpage first"); return; }
        boolean next = !prefs.isForceContextMenu(host);
        prefs.setForceContextMenu(host, next);
        TabManager.BrowserTab cur = tabManager.getActiveTab();
        if (cur != null && cur.webView != null) {
            cur.webView.reload();
        }
        onShowToast("Force long-press menu " + (next ? "ON" : "OFF") + " for " + host);
    }

    @Override
    public void onViewPageSource() {
        TabManager.BrowserTab cur = tabManager.getActiveTab();
        if (cur == null || cur.isHome() || cur.webView == null) {
            onShowToast("Open a webpage first");
            return;
        }
        try {
            cur.webView.evaluateJavascript("(function(){return document.documentElement?document.documentElement.outerHTML:'';})();", val -> {
                String decoded = "";
                try {
                    if (val != null && val.length() >= 2 && val.startsWith("\"") && val.endsWith("\"")) {
                        decoded = new org.json.JSONArray("[" + val + "]").optString(0, "");
                    } else if (val != null) {
                        decoded = val;
                    }
                } catch (Exception e) { decoded = val == null ? "" : val; }
                if (decoded.length() > 80000) decoded = decoded.substring(0, 80000) + "\n\n/* ... truncated at 80 KB for speed ... */";
                CleanSheets.showPageSourceSheet(MainActivity.this, MainActivity.this, cur.url, decoded);
            });
        } catch (Exception e) {
            onShowToast("Could not read page source");
        }
    }

    @Override
    public void onViewPageResources() {
        TabManager.BrowserTab cur = tabManager.getActiveTab();
        if (cur == null || cur.isHome() || cur.webView == null) {
            onShowToast("Open a webpage first");
            return;
        }
        String js = "(function(){try{var out=[];var add=function(t,u){if(u&&u.indexOf('http')===0&&out.length<80)out.push(t+'|'+u);};"
                + "document.querySelectorAll('video,video source').forEach(function(e){add('VIDEO',e.currentSrc||e.src);});"
                + "document.querySelectorAll('audio,audio source').forEach(function(e){add('AUDIO',e.currentSrc||e.src);});"
                + "document.querySelectorAll('img').forEach(function(e){add('IMAGE',e.currentSrc||e.src);});"
                + "document.querySelectorAll('script[src]').forEach(function(e){add('SCRIPT',e.src);});"
                + "document.querySelectorAll('link[rel=stylesheet]').forEach(function(e){add('CSS',e.href);});"
                + "return JSON.stringify(out);}catch(e){return '[]';}})();";
        try {
            cur.webView.evaluateJavascript(js, val -> {
                java.util.List<String> items = new java.util.ArrayList<>();
                try {
                    String raw = val;
                    if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                        raw = new org.json.JSONArray("[" + raw + "]").optString(0, "[]");
                    }
                    org.json.JSONArray arr = new org.json.JSONArray(raw == null ? "[]" : raw);
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    for (int i = 0; i < arr.length(); i++) {
                        String row = arr.optString(i, "");
                        if (!row.isEmpty() && seen.add(row)) items.add(row);
                    }
                } catch (Exception ignored) { }
                CleanSheets.showPageResourcesSheet(MainActivity.this, MainActivity.this, cur.url, items);
            });
        } catch (Exception e) {
            onShowToast("Could not inspect page resources");
        }
    }

    @Override
    public void onRememberTabsAndExit() {
        java.util.List<String> urls = new java.util.ArrayList<>();
        for (TabManager.BrowserTab t : tabManager.getTabs()) {
            if (!t.isBurn && !t.isHome() && t.url != null && t.url.startsWith("http")) {
                urls.add(t.url);
            }
        }
        prefs.saveSessionTabs(urls);
        onShowToast("Saved " + urls.size() + " tab(s) for next launch");
        onStartAppExit();
    }

    @Override
    public void onExitWithClear(boolean clearHistory, boolean clearCache, boolean clearCookies, boolean closeTabs) {
        if (clearHistory) store.clearHistory();
        if (clearCache) tabManager.clearCacheOnAll(true);
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
        }
        if (closeTabs) tabManager.closeAllTabs();
        onShowToast("Cleared selected data");
        onStartAppExit();
    }

    private void promptExternalAppPermission(String url, Intent safeExt) {
        if (isFinishing() || isDestroyed()) return;
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Prefs.Palette pal = prefs.getPalette(false);
            android.app.Dialog dlg = new android.app.Dialog(this, R.style.Theme_BrowseZ_Dialog);
            dlg.setCanceledOnTouchOutside(true);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad = UiDrawables.dp(this, 18);
            box.setPadding(pad, pad, pad, pad);
            box.setBackground(UiDrawables.roundRect(pal.sheetBg, UiDrawables.dp(this, 22), UiDrawables.dp(this, 1), pal.border));

            TextView title = UiDrawables.makeLabel(this, "Open External App?", 16f, pal.textPrimary, true);
            box.addView(title);
            String shortUrl = url != null && url.length() > 90 ? url.substring(0, 90) + "..." : (url == null ? "" : url);
            TextView body = UiDrawables.makeLabel(this,
                    "This webpage wants to open an external mobile app:\n" + shortUrl + "\n\nBrowseZ blocked automatic launch for your safety.",
                    12.5f, pal.textSecondary, false);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiDrawables.dp(this, 8);
            blp.bottomMargin = UiDrawables.dp(this, 14);
            box.addView(body, blp);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            TextView blockBtn = UiDrawables.makePillButton(this, "Block", false, pal);
            blockBtn.setOnClickListener(v -> {
                pendingBlockedAds.incrementAndGet();
                dlg.dismiss();
                onShowToast("Blocked external app launch");
            });
            TextView allowBtn = UiDrawables.makePillButton(this, "Allow Once", true, pal);
            allowBtn.setOnClickListener(v -> {
                dlg.dismiss();
                try {
                    Intent target = safeExt != null ? safeExt : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(target);
                } catch (Exception e) {
                    onShowToast("No app found to open this link");
                }
            });
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = UiDrawables.dp(this, 8);
            btns.addView(blockBtn, lp1);
            btns.addView(allowBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(btns);

            FrameLayout wrap = new FrameLayout(this);
            wrap.setBackgroundColor(Color.argb(140, 0, 0, 0));
            wrap.setOnClickListener(v -> dlg.dismiss());
            FrameLayout.LayoutParams wp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            int m = UiDrawables.dp(this, 20);
            wp.setMargins(m, m, m, m);
            box.setClickable(true);
            wrap.addView(box, wp);
            dlg.setContentView(wrap);
            if (dlg.getWindow() != null) {
                dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            dlg.show();
        });
    }

    /** Turbo RAM Guard: suspends inactive background tabs cleanly under memory pressure. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW && tabManager != null) {
            TabManager.BrowserTab active = tabManager.getActiveTab();
            for (TabManager.BrowserTab t : tabManager.getTabs()) {
                if (t != active && t.webView != null) {
                    t.webView.onPause();
                }
            }
        }
    }
}
