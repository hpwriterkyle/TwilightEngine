package cn.kr.krskillkeybind;

import com.google.gson.JsonObject;

/** Compatibility entry point; career and gem pages now share the same implementation. */
@Deprecated
public final class JobScreen extends GemScreen {
    public JobScreen(JsonObject state) { super(state, CareerPage.JOBS); }
}
