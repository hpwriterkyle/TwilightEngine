package dev.twilight.fabric;

import dev.vellum.mod.VellumConfig.ServerPages;

/** HELLO enables UI independently of the address. HTML consent belongs to one play connection. */
final class UiConsent {
    private boolean enabled;
    private ServerPages answer;

    ServerPages hello(ServerPages policy) {
        enabled = true;
        return policy == ServerPages.ASK && answer != null ? answer : policy;
    }

    boolean enabled() { return enabled; }
    void answer(boolean allow) { answer = allow ? ServerPages.ALLOW : ServerPages.BLOCK; }
    void disable() { enabled = false; }
    void disconnect() { disable(); answer = null; }
}
