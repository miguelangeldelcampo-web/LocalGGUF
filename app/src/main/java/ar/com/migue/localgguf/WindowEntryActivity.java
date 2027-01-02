package ar.com.migue.localgguf;

import android.app.Activity;
import android.os.Bundle;

/** Optional second launcher icon for opening the conversation directly in a window. */
public final class WindowEntryActivity extends Activity {
    @Override public void onCreate(Bundle state){super.onCreate(state);WindowMode.open(this);finish();}
}
