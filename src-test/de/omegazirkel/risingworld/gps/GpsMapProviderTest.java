package de.omegazirkel.risingworld.gps;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;
import de.omegazirkel.risingworld.gps.TeleportConfirmation.Quote;
import de.omegazirkel.risingworld.tools.bridge.MapLayers.Viewport;
import net.risingworld.api.utils.Vector3d;

public class GpsMapProviderTest {
    private Marker marker(MarkerType type, long created, Vector3d pos) {
        return new Marker(1, 2, type, "group", created, pos, "Home", "marker-forest-default", 0, 0);
    }

    @Test public void scopesHaveDistinctColors() {
        assertEquals(4, Arrays.stream(MarkerType.values()).map(GpsMapProvider::color).distinct().count());
    }

    @Test public void rejectReplacementMovedTargetOrChangedCharge() {
        var position = new Vector3d(12, 34, 56);
        var original = marker(MarkerType.GROUP, 10, position);
        var offered = Quote.of(original, 5, "OZ");
        assertEquals(offered, Quote.of(marker(MarkerType.GROUP, 10, position), 5, "OZ"));
        assertNotEquals(offered, Quote.of(marker(MarkerType.GROUP, 11, position), 5, "OZ"));
        assertNotEquals(offered, Quote.of(original, 6, "OZ"));
        assertNotEquals(offered, Quote.of(original, 5, "Token"));
        position.y++;
        assertNotEquals(offered, Quote.of(original, 5, "OZ"));
    }

    @Test public void regeneratedStaticTargetsIgnoreConstructionTime() {
        var pos = new Vector3d(1, 2, 3);
        assertEquals(Quote.of(marker(MarkerType.STATIC, 1, pos), 0, ""),
                Quote.of(marker(MarkerType.STATIC, 2, pos), 0, ""));
    }

    @Test public void excludeInvalidAndOffscreenTargets() {
        var view = new Viewport(-5, -10, 5, 10, 1);
        assertTrue(GpsMapProvider.inside(view, new Vector3d(-5, 0, -10)));
        assertFalse(GpsMapProvider.inside(view, new Vector3d(5, 0, 0)));
        assertFalse(GpsMapProvider.inside(view, new Vector3d(0, Double.NaN, 0)));
        assertFalse(GpsMapProvider.inside(view, null));
    }

    @Test public void storedMarkersFollowViewerAndCurrentGroupWithoutCaching() throws Exception {
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                var statement = connection.createStatement()) {
            GPSDatabase db = GPSDatabase.createForTesting(connection);
            statement.executeUpdate("INSERT INTO marker (player_id,type,group_name,created_at,pos_x,pos_y,pos_z,name,icon,color,cost) VALUES "
                    + "(17,'PRIVATE','',1,0,0,0,'Mine','pin',0,0),"
                    + "(18,'PRIVATE','',1,0,0,0,'Other','pin',0,0),"
                    + "(18,'GROUP','A',1,0,0,0,'A','pin',0,0),"
                    + "(17,'GROUP','B',1,0,0,0,'B','pin',0,0),"
                    + "(18,'GLOBAL','',1,0,0,0,'Public','pin',0,0)");
            assertEquals(java.util.List.of("Mine"), names(db, MarkerType.PRIVATE, "A"));
            assertEquals(java.util.List.of("A"), names(db, MarkerType.GROUP, "A"));
            assertEquals(java.util.List.of("B"), names(db, MarkerType.GROUP, "B"));
            assertTrue(names(db, MarkerType.GROUP, null).isEmpty());
            assertEquals(java.util.List.of("Public"), names(db, MarkerType.GLOBAL, "A"));
            statement.executeUpdate("DELETE FROM marker WHERE name='Mine'");
            assertTrue(names(db, MarkerType.PRIVATE, "A").isEmpty());
        }
    }

    private java.util.List<String> names(GPSDatabase db, MarkerType type, String group) {
        return TeleportConfirmation.stored(db, type, 17, group, "ASC").stream().map(Marker::getName).toList();
    }
}
