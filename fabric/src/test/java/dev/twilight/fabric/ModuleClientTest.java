package dev.twilight.fabric;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.ClientModules;
import dev.twilight.protocol.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.twilight.protocol.Frame.Type.*;

class ModuleClientTest {
    @Test void onlyAttachedModulesReceiveCompleteSnapshotsAndCanAct() {
        List<Frame> sent = new ArrayList<>();
        List<JsonObject> states = new ArrayList<>();
        var ui = ClientModules.register("market", 2, Map.of("offers", states::add), states::clear);
        assertFalse(ui.action("buy", new JsonObject()));
        ModuleClient.connect(sent::add);
        assertEquals(2, sent.getFirst().data().get("market").getAsInt());
        var version = new JsonObject(); version.addProperty("version", 1);
        ModuleClient.receive(new Frame(ATTACH, 1, "market", version)); assertFalse(ui.active());
        version.addProperty("version", 2); ModuleClient.receive(new Frame(ATTACH, 2, "market", version));
        assertTrue(ui.active());
        var snapshot = new JsonObject(); snapshot.addProperty("name", "装备".repeat(9000));
        assertFalse(ui.action("buy", snapshot));
        assertTrue(ui.action("buy", new JsonObject()));
        assertEquals(EVENT, sent.getLast().type()); assertEquals(2, sent.getLast().session());
        ModuleClient.receive(new Frame(STATE, 2, "other", new JsonObject()));
        ModuleClient.receive(new Frame(STATE, 1, "offers", new JsonObject()));
        Snapshots.publish(2,"offers",snapshot,1,bytes -> ModuleClient.receive(Frame.decode(bytes)));
        assertEquals(List.of(snapshot), states);
        ModuleClient.receive(Frame.control(DETACH,2)); assertFalse(ui.active()); assertTrue(states.isEmpty());
        ModuleClient.receive(new Frame(ATTACH, 3, "market", version)); assertTrue(ui.active());
        ModuleClient.disconnect(); assertFalse(ui.active());
    }

    @Test void serverTemplatesAreConnectionScopedAndOnlyCompleteBundlesBecomeActive() {
        List<Frame> sent = new ArrayList<>();
        var endpoint = ClientModules.registerHtml("books", 2, Map.of(), () -> {}, Set.of("cover", "body"));
        var version = new JsonObject(); version.addProperty("version", 2);
        var attach = new Frame(ATTACH, 45, "books", version);
        try {
            ModuleClient.connect(sent::add);
            assertFalse(ModuleClient.htmlAllowed());
            assertFalse(sent.getFirst().data().has("books"));
            ModuleClient.receive(attach); assertFalse(endpoint.active());
            ModuleClient.disconnect(); sent.clear();
            ModuleClient.connect(sent::add, 40000);
            assertTrue(ModuleClient.htmlAllowed());
            assertTrue(sent.getFirst().data().has("books"));
            ModuleClient.receive(attach);
            var bundle = new JsonObject(); bundle.addProperty("cover", "front");
            ModuleClient.receive(new Frame(STATE,45,"twilight.html",bundle));
            assertFalse(endpoint.active());
            bundle.addProperty("body", "字".repeat(12000));
            Snapshots.publish(45,"twilight.html",bundle,1,bytes -> ModuleClient.receive(Frame.decode(bytes)));
            assertTrue(endpoint.active()); assertEquals("twilight.ready", sent.getLast().key());
            assertEquals("字".repeat(12000), ModuleClient.template("books", "body"));
            bundle.addProperty("body", "next");
            ModuleClient.receive(new Frame(STATE,45,"twilight.html",bundle));
            assertEquals("next", ModuleClient.template("books", "body"));
            bundle.remove("body");
            ModuleClient.receive(new Frame(STATE,45,"twilight.html",bundle));
            assertEquals("next", ModuleClient.template("books", "body"));
            assertEquals(2, sent.size());
        } finally { ModuleClient.disconnect(); }
        assertFalse(ModuleClient.htmlAllowed());
        assertNull(ModuleClient.template("books", "body"));
        assertFalse(endpoint.active());
    }
}
