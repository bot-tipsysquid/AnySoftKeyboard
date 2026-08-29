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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONException;
import org.json.JSONObject;

/** Private, ordered JSON-lines trace used only by the TMM-346 diagnostic build. */
public final class Tmm346InsetTrace {
  public static final String SCHEMA = "tmm346.ask-insets.v1";
  public static final String SOURCE_COMMIT = "8c1db51c8f23d1923d0eb05f70f1bb41d614fb6d";
  private static final String TRACE_FILE = "tmm346-ask-insets.jsonl";
  private static final String TAG = "TMM346";
  private static final AtomicLong CYCLE = new AtomicLong();
  private static final AtomicLong SEQUENCE = new AtomicLong();
  private static final ExecutorService WRITER =
      Executors.newSingleThreadExecutor(
          runnable -> {
            Thread thread = new Thread(runnable, "tmm346-trace-writer");
            thread.setDaemon(true);
            return thread;
          });

  private Tmm346InsetTrace() {}

  public static long beginCycle(Context context, String trigger, boolean restarting) {
    final long cycle = CYCLE.incrementAndGet();
    final JSONObject data = new JSONObject();
    try {
      data.put("trigger", trigger).put("restarting", restarting);
    } catch (JSONException e) {
      Log.w(TAG, "Unable to construct cycle metadata", e);
    }
    record(context, cycle, "cycle_begin", data);
    return cycle;
  }

  public static void record(Context context, long cycle, String event, JSONObject data) {
    final Context applicationContext =
        context.getApplicationContext() == null ? context : context.getApplicationContext();
    final long sequence = SEQUENCE.incrementAndGet();
    final long wallTimeMillis = System.currentTimeMillis();
    final long elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos();
    final String captureThread = Thread.currentThread().getName();
    try {
      WRITER.execute(
          () ->
              writeRecord(
                  applicationContext,
                  cycle,
                  event,
                  data,
                  sequence,
                  wallTimeMillis,
                  elapsedRealtimeNanos,
                  captureThread));
    } catch (RuntimeException e) {
      Log.w(TAG, "Unable to enqueue diagnostic trace row", e);
    }
  }

  private static void writeRecord(
      Context context,
      long cycle,
      String event,
      JSONObject data,
      long sequence,
      long wallTimeMillis,
      long elapsedRealtimeNanos,
      String captureThread) {
    try {
      final JSONObject line =
          new JSONObject()
              .put("schema", SCHEMA)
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
              .put("captureThread", captureThread)
              .put("writerThread", Thread.currentThread().getName())
              .put("sequence", sequence)
              .put("cycle", cycle)
              .put("event", event)
              .put("wallTimeMillis", wallTimeMillis)
              .put("elapsedRealtimeNanos", elapsedRealtimeNanos)
              .put("data", data == null ? new JSONObject() : data);
      try (OutputStreamWriter writer =
          new OutputStreamWriter(
              context.openFileOutput(TRACE_FILE, Context.MODE_APPEND), StandardCharsets.UTF_8)) {
        writer.write(line.toString());
        writer.write('\n');
      }
      Log.i(TAG, "cycle=" + cycle + " sequence=" + sequence + " event=" + event);
    } catch (Exception e) {
      Log.w(TAG, "Unable to persist diagnostic trace row", e);
    }
  }

  public static List<String> readLines(Context context) {
    final Context applicationContext =
        context.getApplicationContext() == null ? context : context.getApplicationContext();
    try {
      return waitFor(
          WRITER.submit(() -> readLinesOnWriter(applicationContext)), Collections.emptyList());
    } catch (RuntimeException e) {
      Log.w(TAG, "Unable to enqueue diagnostic trace read", e);
      return Collections.emptyList();
    }
  }

  private static List<String> readLinesOnWriter(Context context) {
    final List<String> lines = new ArrayList<>();
    try (BufferedReader reader =
        new BufferedReader(
            new InputStreamReader(context.openFileInput(TRACE_FILE), StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) lines.add(line);
    } catch (FileNotFoundException ignored) {
      // No trace has been recorded yet.
    } catch (IOException e) {
      Log.w(TAG, "Unable to read diagnostic trace", e);
    }
    return lines;
  }

  public static void clear(Context context) {
    final Context applicationContext =
        context.getApplicationContext() == null ? context : context.getApplicationContext();
    try {
      waitFor(
          WRITER.submit(
              () -> {
                applicationContext.deleteFile(TRACE_FILE);
                return null;
              }),
          null);
    } catch (RuntimeException e) {
      Log.w(TAG, "Unable to enqueue diagnostic trace clear", e);
    }
  }

  private static <T> T waitFor(Future<T> future, T fallback) {
    try {
      return future.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      Log.w(TAG, "Interrupted while waiting for diagnostic trace I/O", e);
      return fallback;
    } catch (ExecutionException e) {
      Log.w(TAG, "Diagnostic trace I/O failed", e.getCause());
      return fallback;
    }
  }
}
