package com.anysoftkeyboard.diagnostics;

import android.content.Context;
import android.content.Intent;
import androidx.test.core.app.ApplicationProvider;
import com.anysoftkeyboard.AnySoftKeyboardRobolectricTestRunner;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AnySoftKeyboardRobolectricTestRunner.class)
public class Tmm346TraceActivityTest {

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
  public void buildShareIntentIncludesExactJsonLines() throws Exception {
    long cycle = Tmm346InsetTrace.beginCycle(mContext, "test", false);
    Tmm346InsetTrace.record(
        mContext, cycle, "insets_applied", new JSONObject().put("finalPadding", 144));

    Intent intent = Tmm346TraceActivity.buildShareIntent(mContext);

    Assert.assertEquals(Intent.ACTION_SEND, intent.getAction());
    Assert.assertEquals("application/x-ndjson", intent.getType());
    String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
    Assert.assertNotNull(shared);
    Assert.assertEquals(String.join("\n", Tmm346InsetTrace.readLines(mContext)) + "\n", shared);
    Assert.assertTrue(shared.contains("\"finalPadding\":144"));
  }
}
