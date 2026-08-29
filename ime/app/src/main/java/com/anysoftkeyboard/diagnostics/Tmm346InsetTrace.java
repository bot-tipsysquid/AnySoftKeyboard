package com.anysoftkeyboard.diagnostics;

import android.content.Context;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import com.menny.android.anysoftkeyboard.BuildConfig;
import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONException;
import org.json.JSONObject;

/** Durable JSON-lines trace for the TMM-346 inset diagnostic build. */
public final class Tmm346InsetTrace {

  public static final String SCHEMA = "tmm346.ask-insets.v1";
  public static final String SOURCE_COMMIT = "8c1db51c8f23d1923d0eb05f70f1bb41d614fb6d";
  private static final String TAG = "TMM346";
  private static final String TRACE_FILE = "tmm346-ask-insets.jsonl";
  private static final AtomicLong SEQUENCE = new AtomicLong();
  private static final AtomicLong CYCLE = new AtomicLong();

  private Tmm346InsetTrace() {}

  public static synchronized long beginCycle(Context context, String trigger, boolean restarting) {
    long cycle = CYCLE.incrementAndGet();
    try {
      record(
          context,
          cycle,
          "cycle_begin",
          new JSONObject().put("trigger", trigger).put("restarting", restarting));
    } catch (JSONException e) {
      Log.e(TAG, "Could not create cycle metadata", e);
    }
    return cycle;
  }

  public static synchronized void record(
      Context context, long cycle, String event, JSONObject data) {
    JSONObject line = new JSONObject();
    try {
      line.put("schema", SCHEMA)
          .put("sourceCommit", SOURCE_COMMIT)
          .put("packageName", context.getPackageName())
          .put("versionName", BuildConfig.VERSION_NAME)
          .put("versionCode", BuildConfig.VERSION_CODE)
          .put("manufacturer", Build.MANUFACTURER)
          .put("model", Build.MODEL)
          .put("device", Build.DEVICE)
          .put("buildFingerprint", Build.FINGERPRINT)
          .put("buildDisplay", Build.DISPLAY)
          .put("buildIncremental", Build.VERSION.INCREMENTAL)
          .put("securityPatch", Build.VERSION.SECURITY_PATCH)
          .put("sdkInt", Build.VERSION.SDK_INT)
          .put("processId", Process.myPid())
          .put("sequence", SEQUENCE.incrementAndGet())
          .put("cycle", cycle)
          .put("event", event)
          .put("wallTimeMillis", System.currentTimeMillis())
          .put("elapsedRealtimeNanos", SystemClock.elapsedRealtimeNanos())
          .put("data", data == null ? new JSONObject() : data);
      String jsonLine = line.toString();
      try (OutputStreamWriter writer =
          new OutputStreamWriter(
              context.openFileOutput(TRACE_FILE, Context.MODE_APPEND), StandardCharsets.UTF_8)) {
        writer.write(jsonLine);
        writer.write('\n');
      }
      Log.i(TAG, jsonLine);
    } catch (JSONException | IOException e) {
      Log.e(TAG, "Could not append diagnostic trace", e);
    }
  }

  public static synchronized List<String> readLines(Context context) {
    List<String> lines = new ArrayList<>();
    try (BufferedReader reader =
        new BufferedReader(
            new InputStreamReader(context.openFileInput(TRACE_FILE), StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (!line.isEmpty()) lines.add(line);
      }
    } catch (FileNotFoundException ignored) {
      // No trace has been recorded yet.
    } catch (IOException e) {
      Log.e(TAG, "Could not read diagnostic trace", e);
    }
    return lines;
  }

  public static synchronized void clear(Context context) {
    if (!context.deleteFile(TRACE_FILE) && !readLines(context).isEmpty()) {
      Log.w(TAG, "Could not clear diagnostic trace");
    }
  }
}
