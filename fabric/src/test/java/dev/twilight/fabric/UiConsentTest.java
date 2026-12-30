package dev.twilight.fabric;

import org.junit.jupiter.api.Test;
import static dev.vellum.mod.VellumConfig.ServerPages.*;
import static org.junit.jupiter.api.Assertions.*;

class UiConsentTest {
    @Test void anyServerHandshakeEnablesUiWithoutAnAddressCheck() {
        var consent = new UiConsent();
        assertFalse(consent.enabled());
        assertEquals(ALLOW, consent.hello(ALLOW));
        assertTrue(consent.enabled());
        consent.disable();
        assertFalse(consent.enabled());
        assertEquals(ALLOW, consent.hello(ALLOW));
        assertTrue(consent.enabled());
    }

    @Test void blockingRemoteHtmlDoesNotDisableResourcePages() {
        var consent = new UiConsent();
        assertEquals(BLOCK, consent.hello(BLOCK));
        assertTrue(consent.enabled());
    }

    @Test void askOncePerConnectionAndRespectExplicitBlockAfterApproval() {
        for (boolean allow : new boolean[]{true, false}) {
            var consent = new UiConsent();
            assertEquals(ASK, consent.hello(ASK));
            consent.answer(allow);
            consent.disable();
            assertEquals(allow ? ALLOW : BLOCK, consent.hello(ASK));
            assertEquals(BLOCK, consent.hello(BLOCK));
            consent.disconnect();
            assertFalse(consent.enabled());
            assertEquals(ASK, consent.hello(ASK));
        }
    }
}
