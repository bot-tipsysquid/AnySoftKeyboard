package com.anysoftkeyboard.diagnostics;

import android.content.Context;
import android.os.Process;
import androidx.test.core.app.ApplicationProvider;
import com.anysoftkeyboard.AnySoftKeyboardRobolectricTestRunner;
import java.util.List;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AnySoftKeyboardRobolectricTestRunner.class)
public class Tmm346InsetTraceTest {

  private Context mContext;

  @Before
  public void setUp() {
    mContext = ApplicationProvider.getApplicationContext();
    Tmm346InsetTrace.clear(mContext);
  }

  @After
  public void tearDown() {
    Tmm346InsetTrace.clear(mContext);
  }

  @Test
  public void beginCycleAndRecordProduceOrderedJsonLines() throws Exception {
    String callingThread = Thread.currentThread().getName();
    long cycle = Tmm346InsetTrace.beginCycle(mContext, "onStartInputView", true);
    JSONObject data = new JSONObject().put("finalPadding", 144).put("navBottom", 126);

    Tmm346InsetTrace.record(mContext, cycle, "insets_applied", data);

    List<String> lines = Tmm346InsetTrace.readLines(mContext);
    Assert.assertEquals(2, lines.size());

    JSONObject begin = new JSONObject(lines.get(0));
    JSONObject applied = new JSONObject(lines.get(1));
    Assert.assertEquals("tmm346.ask-insets.v1", begin.getString("schema"));
    Assert.assertEquals(
        "8c1db51c8f23d1923d0eb05f70f1bb41d614fb6d", begin.getString("sourceCommit"));
    Assert.assertEquals(Process.myPid(), begin.getInt("processId"));
    Assert.assertEquals(callingThread, begin.getString("captureThread"));
    Assert.assertNotEquals(callingThread, begin.getString("writerThread"));
    Assert.assertEquals(begin.getString("writerThread"), applied.getString("writerThread"));
    Assert.assertTrue(begin.has("device"));
    Assert.assertTrue(begin.has("buildFingerprint"));
    Assert.assertEquals("cycle_begin", begin.getString("event"));
    Assert.assertEquals("onStartInputView", begin.getJSONObject("data").getString("trigger"));
    Assert.assertTrue(begin.getJSONObject("data").getBoolean("restarting"));
    Assert.assertEquals(cycle, begin.getLong("cycle"));
    Assert.assertEquals(cycle, applied.getLong("cycle"));
    Assert.assertEquals("insets_applied", applied.getString("event"));
    Assert.assertEquals(144, applied.getJSONObject("data").getInt("finalPadding"));
    Assert.assertEquals(126, applied.getJSONObject("data").getInt("navBottom"));
    Assert.assertTrue(applied.getLong("sequence") > begin.getLong("sequence"));
    Assert.assertTrue(applied.getLong("wallTimeMillis") > 0);
    Assert.assertTrue(applied.getLong("elapsedRealtimeNanos") > 0);
  }

  @Test
  public void clearRemovesRecordedTrace() throws Exception {
    long cycle = Tmm346InsetTrace.beginCycle(mContext, "test", false);
    Tmm346InsetTrace.record(mContext, cycle, "sample", new JSONObject());

    Tmm346InsetTrace.clear(mContext);

    Assert.assertTrue(Tmm346InsetTrace.readLines(mContext).isEmpty());
  }
}
