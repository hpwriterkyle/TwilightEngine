package dev.twilight.fabric.api;

import com.google.gson.JsonObject;
import dev.twilight.fabric.ModuleClient;
import java.util.Map;
import java.util.function.Consumer;

/** Register once from a client initializer. No mapped Minecraft types cross this API. */
public final class ClientModules {
    private ClientModules() {}

    public static Endpoint register(String name, int version, Map<String, Consumer<JsonObject>> topics, Runnable reset) {
        return ModuleClient.register(name, version, topics, reset);
    }

    /** Advertise only to a server allowed to send inline HTML. The names are the required root ids. */
    public static Endpoint registerHtml(String name, int version, Map<String, Consumer<JsonObject>> topics,
                                        Runnable reset, java.util.Set<String> templates) {
        return ModuleClient.registerHtml(name, version, topics, reset, templates);
    }

    public interface Endpoint {
        boolean active();
        /** Client thread only. False if inactive or if the arguments exceed 2 KiB. */
        boolean action(String name, JsonObject args);
    }
}
