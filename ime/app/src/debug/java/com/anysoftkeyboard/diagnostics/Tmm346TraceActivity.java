package com.anysoftkeyboard.diagnostics;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** On-device viewer and share surface for TMM-346 JSON-lines traces. */
public class Tmm346TraceActivity extends Activity {

  private TextView mTraceView;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setTitle("ASK TMM-346 diagnostics");

    int padding = Math.round(16 * getResources().getDisplayMetrics().density);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(padding, padding, padding, padding);

    TextView instructions = new TextView(this);
    instructions.setText(
        "1. Enable the TMM-346 keyboard in Android input-method settings.\n"
            + "2. Select it in a text field.\n"
            + "3. Tap ASK's microphone, enter Google voice typing, and return.\n"
            + "4. Return here and Share trace. The trace records geometry and insets, never typed"
            + " text.");
    instructions.setTextIsSelectable(true);
    root.addView(
        instructions,
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    Button openImeSettings = new Button(this);
    openImeSettings.setText("Open input-method settings");
    openImeSettings.setOnClickListener(
        ignored -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
    root.addView(openImeSettings);

    Button share = new Button(this);
    share.setText("Share trace");
    share.setOnClickListener(
        ignored ->
            startActivity(Intent.createChooser(buildShareIntent(this), "Export TMM-346 trace")));
    root.addView(share);

    Button clear = new Button(this);
    clear.setText("Clear trace");
    clear.setOnClickListener(
        ignored -> {
          Tmm346InsetTrace.clear(this);
          refreshTrace();
        });
    root.addView(clear);

    mTraceView = new TextView(this);
    mTraceView.setTextIsSelectable(true);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(
        mTraceView,
        new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

    setContentView(root);
    refreshTrace();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (mTraceView != null) refreshTrace();
  }

  private void refreshTrace() {
    List<String> lines = Tmm346InsetTrace.readLines(this);
    mTraceView.setText(
        lines.isEmpty() ? "No trace events recorded yet." : String.join("\n", lines));
  }

  public static Intent buildShareIntent(Context context) {
    List<String> lines = Tmm346InsetTrace.readLines(context);
    String text = lines.isEmpty() ? "" : String.join("\n", lines) + "\n";
    return new Intent(Intent.ACTION_SEND)
        .setType("application/x-ndjson")
        .putExtra(Intent.EXTRA_SUBJECT, "AnySoftKeyboard TMM-346 inset trace")
        .putExtra(Intent.EXTRA_TEXT, text);
  }
}
