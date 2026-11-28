package de.omegazirkel.risingworld.gps;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

public class GpsEventSettingsMigrationTest {
    @Test
    public void loadsIndependentEventSwitchesWithDefaultsEnabled() throws Exception {
        Path file = Files.createTempDirectory("oz-gps-event-switches").resolve("settings.world.json");
        Files.writeString(file, "{\"eventLogs\":{\"teleport\":{\"private\":{\"enabled\":false}}}}");
        PluginSettings settings = PluginSettings.getInstance();
        settings.initSettings(file.toString());
        var received = new java.util.ArrayList<de.omegazirkel.risingworld.tools.bridge.AuditEvent>();
        try (var registration = de.omegazirkel.risingworld.tools.bridge.EventBridge.register(received::add)) {
            java.util.function.Supplier<de.omegazirkel.risingworld.tools.bridge.AuditEvent> event = () ->
                    new de.omegazirkel.risingworld.tools.bridge.AuditEvent(null, null,
                            de.omegazirkel.risingworld.tools.bridge.EventMessage.literal("test"),
                            java.time.Instant.now(), "test", "gps", "default");
            assertFalse(settings.eventLogs.publish("teleport.private", event));
            assertTrue(settings.eventLogs.publish("teleport.static", event));
            Files.writeString(file, "{}");
            settings.initSettings(file.toString());
            assertTrue(settings.eventLogs.publish("teleport.private", event));
        }
    }

    @Test
    public void preservesOldChoicesAndPrefersNewSettings() throws Exception {
        Path settingsFile = Files.createTempDirectory("oz-gps-event-settings-").resolve("settings.world.json");
        PluginSettings settings = PluginSettings.getInstance();

        Files.writeString(settingsFile, "{\"discord\":{\"gPSIncludeMarkerName\":false,"
                + "\"gPSIncludeMarkerPosition\":false}}");
        settings.initSettings(settingsFile.toString());
        assertFalse(settings.eventIncludeMarkerName);
        assertFalse(settings.eventIncludeMarkerPosition);

        Files.writeString(settingsFile, "{\"discord\":{\"gPSIncludeMarkerName\":false,"
                + "\"gPSIncludeMarkerPosition\":false},\"general\":{\"eventIncludeMarkerName\":true,"
                + "\"eventIncludeMarkerPosition\":true}}");
        settings.initSettings(settingsFile.toString());
        assertTrue(settings.eventIncludeMarkerName);
        assertTrue(settings.eventIncludeMarkerPosition);
    }
}
