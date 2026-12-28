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
}
