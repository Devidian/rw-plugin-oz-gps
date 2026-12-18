package de.omegazirkel.risingworld.gps;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import org.junit.Test;

import de.omegazirkel.risingworld.gps.exports.GpsMarkerExportService;
import net.risingworld.api.utils.Vector3d;

public class MarkerPersistenceFailureTest {
    @Test
    public void failedInsertDoesNotAssignAnEarlierRowId() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            GPSDatabase database = GPSDatabase.createForTesting(connection);
            Marker first = marker("first");
            database.saveMarker(first);
            assertNotNull(first.getId());
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TRIGGER reject_marker BEFORE INSERT ON marker BEGIN SELECT RAISE(FAIL, 'injected'); END");
            }
            Marker rejected = marker("rejected");
            database.saveMarker(rejected);
            assertNull("failed insertion must not reuse the previous row ID", rejected.getId());
            assertFalse(database.saveMarkerResult(marker("second rejected")));
            try (Statement statement = connection.createStatement();
                    var rows = statement.executeQuery("SELECT count(*) FROM marker")) {
                assertEquals(1, rows.getInt(1));
            }
        }
    }

    @Test
    public void updateReportsMissingRowAndValidUpdateSucceeds() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            GPSDatabase database = GPSDatabase.createForTesting(connection);
            Marker marker = marker("first");
            assertTrue(database.saveMarkerResult(marker));
            marker.setName("updated");
            assertTrue(database.saveMarkerResult(marker));
            try (Statement statement = connection.createStatement()) {
                assertEquals(1, statement.executeUpdate("DELETE FROM marker"));
            }
            assertFalse(database.saveMarkerResult(marker));
        }
    }

    @Test
    public void distantMarkerRetainsPrecisionThroughStorageAndMapExport() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            GPSDatabase database = GPSDatabase.createForTesting(connection);
            double boundary = 33_554_432.0;
            Vector3d position = new Vector3d(boundary - 0.125, 10.25, -boundary - 0.125);
            Marker marker = new Marker(42, MarkerType.GLOBAL, null, position, "distant", "marker", 0, 0);
            assertTrue(database.saveMarkerResult(marker));

            Vector3d stored = database.getGlobalMarkers("DESC").getFirst().getPosition();
            assertEquals(position.x, stored.x, 0.0);
            assertEquals(position.y, stored.y, 0.0);
            assertEquals(position.z, stored.z, 0.0);
            var export = new GpsMarkerExportService(connection).exportGlobalMarkers(null).markers().getFirst();
            assertEquals(position.x, export.x(), 0.0);
            assertEquals(position.y, export.y(), 0.0);
            assertEquals(position.z, export.z(), 0.0);
        }
    }

    private Marker marker(String name) {
        return new Marker(42, MarkerType.PRIVATE, null, new Vector3d(1, 2, 3), name, "marker", 0, 0);
    }
}
