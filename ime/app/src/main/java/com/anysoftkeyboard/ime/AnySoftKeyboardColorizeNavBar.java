package com.anysoftkeyboard.ime;

import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.anysoftkeyboard.base.utils.CompatUtils;
import com.anysoftkeyboard.base.utils.Logger;
import com.anysoftkeyboard.diagnostics.Tmm346InsetTrace;
import com.anysoftkeyboard.keyboards.views.KeyboardViewContainerView;
import com.anysoftkeyboard.rx.GenericOnError;
import com.menny.android.anysoftkeyboard.R;
import java.util.Iterator;
import org.json.JSONException;
import org.json.JSONObject;

public abstract class AnySoftKeyboardColorizeNavBar extends AnySoftKeyboardIncognito {

  private boolean mPrefsToShow;

  private int mNavigationBarMinHeight;
  private int mExtraBottomPadding = 0;
  private long mTmm346TraceCycle;

  @Override
  public void onCreate() {
    super.onCreate();
    mNavigationBarMinHeight =
        getResources().getDimensionPixelOffset(R.dimen.navigation_bar_min_height);

    Logger.d(TAG, "Colorized nav-bar using WindowInsets (modern approach)");

    if (Build.VERSION.SDK_INT >= 35) {
      // Edge-to-edge is enforced on Android 15+, always enable colorized nav bar
      mPrefsToShow = true;
    } else {
      addDisposable(
          prefs()
              .getBoolean(
                  R.string.settings_key_colorize_nav_bar, R.bool.settings_default_colorize_nav_bar)
              .asObservable()
              .subscribe(
                  val -> {
                    mPrefsToShow = val;
                    // Re-setup WindowInsets when preference changes, but only if window is
                    // available
                    // This prevents issues in test environments or during initialization
                    if (getWindow() != null
                        && getWindow().getWindow() != null
                        && getInputViewContainer() != null) {
                      setupWindowInsets();
                    }
                  },
                  GenericOnError.onError("settings_key_colorize_nav_bar")));
    }

    addDisposable(
        prefs()
            .getInteger(
                R.string.settings_key_bottom_extra_padding_in_portrait,
                R.integer.settings_default_bottom_extra_padding_in_portrait)
            .asObservable()
            .subscribe(
                val ->
                    mExtraBottomPadding =
                        Math.max(0, (int) getResources().getDisplayMetrics().density * val),
                GenericOnError.onError("settings_key_bottom_extra_padding_in_portrait")));
  }

  private int getMinimumBottomPadding() {
    return (getCurrentOrientation() == Configuration.ORIENTATION_PORTRAIT ? mExtraBottomPadding : 0)
        + mNavigationBarMinHeight;
  }

  @Override
  public void onConfigurationChanged(Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    mNavigationBarMinHeight =
        getResources().getDimensionPixelOffset(R.dimen.navigation_bar_min_height);
    recordDiagnosticSnapshot(
        "configuration_changed", currentOrNewDiagnosticCycle("configuration_changed"), null, null);
    // WindowInsets will automatically be re-dispatched on configuration changes,
    // so no need to manually recalculate navigation bar height
  }

  @Override
  public void onStartInputView(EditorInfo info, boolean restarting) {
    final long cycle = Tmm346InsetTrace.beginCycle(this, "onStartInputView", restarting);
    mTmm346TraceCycle = cycle;
    final JSONObject editor = createEditorSnapshot(info, restarting);
    recordDiagnosticSnapshot("on_start_input_view_entry", cycle, null, editor);
    super.onStartInputView(info, restarting);
    recordDiagnosticSnapshot("on_start_input_view_after_super", cycle, null, editor);
    setupWindowInsets(cycle);
  }

  private void setupWindowInsets() {
    final long cycle = Tmm346InsetTrace.beginCycle(this, "setupWindowInsets", false);
    mTmm346TraceCycle = cycle;
    setupWindowInsets(cycle);
  }

  private void setupWindowInsets(long cycle) {
    final var w = getWindow().getWindow();
    final var inputContainer = getInputViewContainer();

    if (w == null || inputContainer == null) {
      Logger.w(TAG, "Window or container null, skipping WindowInsets setup");
      recordDiagnosticSnapshot("setup_window_insets_skipped", cycle, null, null);
      return;
    }

    if (mPrefsToShow) {
      Logger.d(TAG, "Setting up WindowInsets-based colorized nav-bar");

      // Configure window for edge-to-edge on all API levels
      w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
      w.setNavigationBarColor(Color.TRANSPARENT);

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // API 30+: Use modern WindowCompat API
        WindowCompat.setDecorFitsSystemWindows(w, false);
      } else {
        // API 29 and below: Use legacy system UI flags for edge-to-edge
        w.getDecorView()
            .setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
      }

      recordDiagnosticSnapshot("setup_window_insets", cycle, null, null);

      // Set up WindowInsets listener on the decor view
      ViewCompat.setOnApplyWindowInsetsListener(
          w.getDecorView(),
          (v, windowInsets) -> {
            if (windowInsets == null) {
              Logger.w(TAG, "WindowInsets is null, skipping padding update");
              recordDiagnosticSnapshot("insets_callback_null", cycle, null, null);
              return WindowInsetsCompat.CONSUMED;
            }

            try {
              // Get navigation bar insets from the system
              // We use systemBars() to get the most comprehensive insets (including caption
              // bar, etc.)
              // and displayCutout() to handle notches.
              final androidx.core.graphics.Insets navBarInsets =
                  windowInsets.getInsets(
                      WindowInsetsCompat.Type.systemBars()
                          | WindowInsetsCompat.Type.displayCutout());

              // Calculate the bottom padding, respecting minimum and user preferences
              final int minimumBottomPadding = getMinimumBottomPadding();
              final int previousBottomPadding = inputContainer.getBottomPaddingForDiagnostics();
              final int bottomPadding = Math.max(navBarInsets.bottom, minimumBottomPadding);

              Logger.d(
                  TAG,
                  "WindowInsets applied: navBar.bottom=%d, minimumPadding=%d, final padding=%d",
                  navBarInsets.bottom,
                  minimumBottomPadding,
                  bottomPadding);

              recordDiagnosticSnapshot(
                  "insets_callback_before_apply",
                  cycle,
                  windowInsets,
                  createPaddingCalculation(
                      navBarInsets, previousBottomPadding, minimumBottomPadding, bottomPadding));

              // Apply padding to the container
              inputContainer.setBottomPadding(bottomPadding);
              recordDiagnosticSnapshot(
                  "insets_callback_after_apply",
                  cycle,
                  windowInsets,
                  createPaddingCalculation(
                      navBarInsets, previousBottomPadding, minimumBottomPadding, bottomPadding));
              inputContainer.post(
                  () ->
                      recordDiagnosticSnapshot(
                          "post_apply_layout",
                          cycle,
                          ViewCompat.getRootWindowInsets(w.getDecorView()),
                          createPaddingCalculation(
                              navBarInsets,
                              previousBottomPadding,
                              minimumBottomPadding,
                              bottomPadding)));

              // Return insets unconsumed to allow other views to handle them if needed
              return windowInsets;
            } catch (Exception e) {
              Logger.w(TAG, "Error processing WindowInsets, applying minimum padding", e);
              recordDiagnosticError("insets_callback_error", cycle, e);
              inputContainer.setBottomPadding(getMinimumBottomPadding());
              return WindowInsetsCompat.CONSUMED;
            }
          });

      // Request insets to be applied immediately to ensure the listener is called
      // This fixes a potential race condition where the initial insets might be
      // missed
      // We post this to avoid potential recursion or layout issues during setup
      w.getDecorView()
          .post(
              () -> {
                try {
                  // Robolectric has issues with dispatching insets in some configurations
                  // (causing NPE in ViewGroup.dispatchApplyWindowInsets).
                  // We skip this explicit request in tests.
                  if (!CompatUtils.isRobolectric()) {
                    // Fetch the window again to ensure it's still valid and attached
                    final var currentWindow = getWindow().getWindow();
                    if (currentWindow != null) {
                      recordDiagnosticSnapshot(
                          "request_apply_insets", cycle, null, new JSONObject());
                      ViewCompat.requestApplyInsets(currentWindow.getDecorView());
                    }
                  }
                } catch (Exception e) {
                  Logger.w(TAG, "Failed to apply insets", e);
                  recordDiagnosticError("request_apply_insets_error", cycle, e);
                }
              });

    } else {
      Logger.d(TAG, "Clearing colorized nav-bar (prefs disabled)");
      recordDiagnosticSnapshot("clear_colorized_nav_bar", cycle, null, null);
      // Remove the insets listener FIRST before clearing window settings
      ViewCompat.setOnApplyWindowInsetsListener(w.getDecorView(), null);
      clearColorizedNavBar(w, inputContainer);
    }
  }

  @Override
  public void onFinishInputView(boolean finishingInput) {
    final long cycle = currentOrNewDiagnosticCycle("onFinishInputView");
    recordDiagnosticSnapshot(
        "on_finish_input_view_entry",
        cycle,
        null,
        createBooleanData("finishingInput", finishingInput));
    super.onFinishInputView(finishingInput);
    recordDiagnosticSnapshot(
        "on_finish_input_view_after_super",
        cycle,
        null,
        createBooleanData("finishingInput", finishingInput));
  }

  @Override
  public void onWindowShown() {
    super.onWindowShown();
    recordDiagnosticSnapshot(
        "on_window_shown", currentOrNewDiagnosticCycle("onWindowShown"), null, null);
  }

  @Override
  public void onWindowHidden() {
    recordDiagnosticSnapshot(
        "on_window_hidden_entry", currentOrNewDiagnosticCycle("onWindowHidden"), null, null);
    super.onWindowHidden();
    recordDiagnosticSnapshot(
        "on_window_hidden_after_super", currentOrNewDiagnosticCycle("onWindowHidden"), null, null);
  }

  private long currentOrNewDiagnosticCycle(String trigger) {
    if (mTmm346TraceCycle == 0) {
      mTmm346TraceCycle = Tmm346InsetTrace.beginCycle(this, trigger, false);
    }
    return mTmm346TraceCycle;
  }

  private JSONObject createEditorSnapshot(@Nullable EditorInfo info, boolean restarting) {
    final JSONObject editor = new JSONObject();
    try {
      editor.put("restarting", restarting);
      if (info == null) {
        editor.put("available", false);
      } else {
        editor
            .put("available", true)
            .put("inputType", info.inputType)
            .put("imeOptions", info.imeOptions)
            .put("fieldId", info.fieldId)
            .put("packageName", info.packageName == null ? JSONObject.NULL : info.packageName);
      }
    } catch (JSONException e) {
      Logger.w(TAG, "Failed to create TMM-346 editor snapshot", e);
    }
    final JSONObject data = new JSONObject();
    try {
      data.put("editor", editor);
    } catch (JSONException e) {
      Logger.w(TAG, "Failed to wrap TMM-346 editor snapshot", e);
    }
    return data;
  }

  private JSONObject createBooleanData(String key, boolean value) {
    final JSONObject data = new JSONObject();
    try {
      data.put(key, value);
    } catch (JSONException e) {
      Logger.w(TAG, "Failed to create TMM-346 boolean data", e);
    }
    return data;
  }

  private JSONObject createPaddingCalculation(
      androidx.core.graphics.Insets queriedInsets,
      int previousPadding,
      int minimumPadding,
      int finalPadding) {
    final JSONObject data = new JSONObject();
    try {
      data.put("queriedSystemBarsAndCutout", insetsValueSnapshot(queriedInsets))
          .put("previousBottomPaddingPx", previousPadding)
          .put("minimumBottomPaddingPx", minimumPadding)
          .put("computedFinalBottomPaddingPx", finalPadding);
    } catch (JSONException e) {
      Logger.w(TAG, "Failed to create TMM-346 padding calculation", e);
    }
    return data;
  }

  private void recordDiagnosticError(String event, long cycle, Exception error) {
    final JSONObject data = new JSONObject();
    try {
      data.put("errorClass", error.getClass().getName())
          .put("errorMessage", error.getMessage() == null ? JSONObject.NULL : error.getMessage());
    } catch (JSONException jsonError) {
      Logger.w(TAG, "Failed to create TMM-346 error data", jsonError);
    }
    recordDiagnosticSnapshot(event, cycle, null, data);
  }

  private void recordDiagnosticSnapshot(
      String event,
      long cycle,
      @Nullable WindowInsetsCompat callbackInsets,
      @Nullable JSONObject additionalData) {
    try {
      final JSONObject data = createDiagnosticSnapshot(callbackInsets);
      if (additionalData != null) {
        final Iterator<String> keys = additionalData.keys();
        while (keys.hasNext()) {
          final String key = keys.next();
          data.put(key, additionalData.get(key));
        }
      }
      Tmm346InsetTrace.record(this, cycle, event, data);
    } catch (Exception e) {
      Logger.w(TAG, "TMM-346 snapshot failed without affecting IME behavior", e);
    }
  }

  private JSONObject createDiagnosticSnapshot(@Nullable WindowInsetsCompat callbackInsets)
      throws JSONException {
    final JSONObject data = new JSONObject();
    final Window window = getWindow() == null ? null : getWindow().getWindow();
    final KeyboardViewContainerView container = getInputViewContainer();
    data.put("orientation", getCurrentOrientation())
        .put("density", getResources().getDisplayMetrics().density)
        .put("scaledDensity", getResources().getDisplayMetrics().scaledDensity)
        .put("screenWidthPx", getResources().getDisplayMetrics().widthPixels)
        .put("screenHeightPx", getResources().getDisplayMetrics().heightPixels)
        .put("targetSdk", getApplicationInfo().targetSdkVersion)
        .put("colorizedNavBarEnabled", mPrefsToShow)
        .put("navigationBarMinHeightPx", mNavigationBarMinHeight)
        .put("extraBottomPaddingPx", mExtraBottomPadding)
        .put("minimumBottomPaddingPx", getMinimumBottomPadding())
        .put(
            "containerBottomPaddingPx",
            container == null ? JSONObject.NULL : container.getBottomPaddingForDiagnostics())
        .put("navigationModeResource", readNavigationModeResource())
        .put("navigationModeSecure", readNavigationModeSecure())
        .put("window", windowSnapshot(window))
        .put("views", viewsSnapshot(window, container));

    final JSONObject insets = new JSONObject();
    insets.put(
        "root",
        windowInsetsSnapshot(
            window == null ? null : ViewCompat.getRootWindowInsets(window.getDecorView())));
    insets.put("callback", windowInsetsSnapshot(callbackInsets));
    data.put("insets", insets);
    return data;
  }

  private int readNavigationModeResource() {
    try {
      final int resourceId =
          getResources().getIdentifier("config_navBarInteractionMode", "integer", "android");
      return resourceId == 0 ? -1 : getResources().getInteger(resourceId);
    } catch (Exception e) {
      return -1;
    }
  }

  private int readNavigationModeSecure() {
    try {
      return Settings.Secure.getInt(getContentResolver(), "navigation_mode", -1);
    } catch (Exception e) {
      return -1;
    }
  }

  private static JSONObject windowSnapshot(@Nullable Window window) throws JSONException {
    final JSONObject snapshot = new JSONObject();
    final JSONObject attributes = new JSONObject();
    snapshot.put("available", window != null).put("attributes", attributes);
    if (window == null) return snapshot;

    final WindowManager.LayoutParams params = window.getAttributes();
    if (params != null) {
      attributes
          .put("x", params.x)
          .put("y", params.y)
          .put("width", params.width)
          .put("height", params.height)
          .put("gravity", params.gravity)
          .put("type", params.type)
          .put("flags", params.flags)
          .put("softInputMode", params.softInputMode);
    }
    snapshot
        .put("navigationBarColor", window.getNavigationBarColor())
        .put("decorSystemUiVisibility", window.getDecorView().getSystemUiVisibility())
        .put("displayRotation", JSONObject.NULL)
        .put("navigationBarContrastEnforced", JSONObject.NULL)
        .put("lightNavigationBars", JSONObject.NULL)
        .put("lightStatusBars", JSONObject.NULL);
    try {
      snapshot.put("displayRotation", window.getWindowManager().getDefaultDisplay().getRotation());
    } catch (Exception e) {
      snapshot.put("displayRotationError", e.getClass().getName());
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      snapshot.put("navigationBarContrastEnforced", window.isNavigationBarContrastEnforced());
    }
    try {
      final var controller = WindowCompat.getInsetsController(window, window.getDecorView());
      snapshot
          .put("lightNavigationBars", controller.isAppearanceLightNavigationBars())
          .put("lightStatusBars", controller.isAppearanceLightStatusBars());
    } catch (Exception e) {
      snapshot.put("insetsControllerError", e.getClass().getName());
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        snapshot.put(
            "currentWindowMetricsBounds",
            rectSnapshot(window.getWindowManager().getCurrentWindowMetrics().getBounds()));
        snapshot.put(
            "maximumWindowMetricsBounds",
            rectSnapshot(window.getWindowManager().getMaximumWindowMetrics().getBounds()));
      } catch (Exception e) {
        snapshot.put("windowMetricsError", e.getClass().getName());
      }
    }
    return snapshot;
  }

  private static JSONObject viewsSnapshot(
      @Nullable Window window, @Nullable KeyboardViewContainerView container) throws JSONException {
    final View decor = window == null ? null : window.getDecorView();
    final View inputArea = window == null ? null : window.findViewById(android.R.id.inputArea);
    final View inputAreaParent =
        inputArea != null && inputArea.getParent() instanceof View parent ? parent : null;
    final View mainKeyboard =
        container != null && container.getStandardKeyboardView() instanceof View view ? view : null;
    return new JSONObject()
        .put("decor", viewSnapshot(decor))
        .put("inputArea", viewSnapshot(inputArea))
        .put("inputAreaParent", viewSnapshot(inputAreaParent))
        .put("inputContainer", viewSnapshot(container))
        .put("mainKeyboard", viewSnapshot(mainKeyboard));
  }

  private static JSONObject viewSnapshot(@Nullable View view) throws JSONException {
    final JSONObject snapshot = new JSONObject();
    snapshot.put("available", view != null);
    if (view == null) return snapshot;

    final int[] location = new int[2];
    try {
      view.getLocationOnScreen(location);
    } catch (Exception ignored) {
      location[0] = Integer.MIN_VALUE;
      location[1] = Integer.MIN_VALUE;
    }
    final Rect globalVisibleRect = new Rect();
    final boolean globallyVisible = view.getGlobalVisibleRect(globalVisibleRect);
    final Rect windowVisibleDisplayFrame = new Rect();
    try {
      view.getWindowVisibleDisplayFrame(windowVisibleDisplayFrame);
    } catch (Exception ignored) {
      windowVisibleDisplayFrame.setEmpty();
    }
    snapshot
        .put("class", view.getClass().getName())
        .put("attached", ViewCompat.isAttachedToWindow(view))
        .put("visibility", view.getVisibility())
        .put("left", view.getLeft())
        .put("top", view.getTop())
        .put("right", view.getRight())
        .put("bottom", view.getBottom())
        .put("width", view.getWidth())
        .put("height", view.getHeight())
        .put("measuredWidth", view.getMeasuredWidth())
        .put("measuredHeight", view.getMeasuredHeight())
        .put("screenX", location[0])
        .put("screenY", location[1])
        .put("translationY", view.getTranslationY())
        .put("y", view.getY())
        .put("paddingTop", view.getPaddingTop())
        .put("paddingBottom", view.getPaddingBottom())
        .put("globallyVisible", globallyVisible)
        .put("globalVisibleRect", rectSnapshot(globalVisibleRect))
        .put("windowVisibleDisplayFrame", rectSnapshot(windowVisibleDisplayFrame));
    if (view.getLayoutParams() != null) {
      snapshot
          .put("layoutWidth", view.getLayoutParams().width)
          .put("layoutHeight", view.getLayoutParams().height);
    }
    return snapshot;
  }

  private static JSONObject windowInsetsSnapshot(@Nullable WindowInsetsCompat windowInsets)
      throws JSONException {
    final JSONObject snapshot = new JSONObject();
    snapshot.put("available", windowInsets != null);
    if (windowInsets == null) return snapshot;

    snapshot
        .put(
            "navigationBars",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())))
        .put(
            "systemBars",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())))
        .put(
            "statusBars",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())))
        .put(
            "captionBar",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.captionBar())))
        .put(
            "displayCutout",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())))
        .put("ime", insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.ime())))
        .put(
            "systemGestures",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.systemGestures())))
        .put(
            "mandatorySystemGestures",
            insetsValueSnapshot(
                windowInsets.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures())))
        .put(
            "tappableElement",
            insetsValueSnapshot(windowInsets.getInsets(WindowInsetsCompat.Type.tappableElement())))
        .put(
            "navigationBarsIgnoringVisibility",
            insetsValueSnapshot(
                windowInsets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())))
        .put(
            "statusBarsIgnoringVisibility",
            insetsValueSnapshot(
                windowInsets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())))
        .put(
            "systemBarsIgnoringVisibility",
            insetsValueSnapshot(
                windowInsets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars())))
        .put(
            "navigationBarsVisible",
            windowInsets.isVisible(WindowInsetsCompat.Type.navigationBars()))
        .put("statusBarsVisible", windowInsets.isVisible(WindowInsetsCompat.Type.statusBars()))
        .put("systemBarsVisible", windowInsets.isVisible(WindowInsetsCompat.Type.systemBars()))
        .put("imeVisible", windowInsets.isVisible(WindowInsetsCompat.Type.ime()));
    return snapshot;
  }

  private static JSONObject insetsValueSnapshot(androidx.core.graphics.Insets insets)
      throws JSONException {
    return new JSONObject()
        .put("left", insets.left)
        .put("top", insets.top)
        .put("right", insets.right)
        .put("bottom", insets.bottom);
  }

  private static JSONObject rectSnapshot(Rect rect) throws JSONException {
    return new JSONObject()
        .put("left", rect.left)
        .put("top", rect.top)
        .put("right", rect.right)
        .put("bottom", rect.bottom)
        .put("width", rect.width())
        .put("height", rect.height());
  }

  private void clearColorizedNavBar(
      @NonNull Window w, @NonNull KeyboardViewContainerView containerView) {
    // Clear flags on all API levels

    w.clearFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      // API 30+: Clear modern WindowCompat setting
      WindowCompat.setDecorFitsSystemWindows(w, true);
    } else {
      // API 29 and below: Clear legacy system UI flags
      w.getDecorView().setSystemUiVisibility(0);
    }
    containerView.setBottomPadding(0);
  }
}
