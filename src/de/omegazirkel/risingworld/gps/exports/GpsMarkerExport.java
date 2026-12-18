package de.omegazirkel.risingworld.gps.exports;

public record GpsMarkerExport(
        int id,
        String name,
        double x,
        double y,
        double z,
        String icon,
        String color,
        long createdAt) {
}
