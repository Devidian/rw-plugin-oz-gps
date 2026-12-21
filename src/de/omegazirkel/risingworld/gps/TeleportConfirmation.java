package de.omegazirkel.risingworld.gps;

import java.util.*;
import java.util.function.BooleanSupplier;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.OZTools;
import net.risingworld.api.Plugin;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.MessageBoxButtons;
import net.risingworld.api.utils.SpawnPointType;
import net.risingworld.api.utils.Vector3d;

/** Shared by the map, radial menu and grid. Only a current affirmative answer can start travel. */
public final class TeleportConfirmation {
    private final Plugin plugin;
    private final I18n t;
    private final Map<Player, Object> pending = new WeakHashMap<>();
    private boolean closed;

    TeleportConfirmation(Plugin plugin, I18n translations) {
        this.plugin = plugin;
        this.t = translations;
    }

    public void close() {
        closed = true;
        pending.clear();
    }

    static String key(MarkerType type) { return type.name().toLowerCase(Locale.ROOT); }

    boolean available(Player player, MarkerType type) {
        if (player == null || !GPSAccessPolicy.canUse(player, type)) return false;
        var settings = PluginSettings.getInstance();
        return switch (type) {
            case STATIC -> settings.enableStaticMarkers;
            case PRIVATE -> settings.enablePrivateMarkers;
            case GROUP -> settings.enableGroupMarkers && player.getPermissionGroup() != null;
            case GLOBAL -> settings.enableGlobalMarkers;
        };
    }

    public record Destination(String id, Marker marker, boolean saveReturn) {}

    List<Destination> destinations(Player player, String layer) {
        for (MarkerType type : MarkerType.values()) {
            if (!key(type).equals(layer) || !available(player, type)) continue;
            if (type == MarkerType.STATIC) return fixed(player);
            List<Marker> markers = stored(GPSDatabase.getInstance(), type, player.getDbID(),
                    player.getPermissionGroup(), GPSPlayerPreferences.markerSortOrder(player));
            return markers.stream().filter(m -> m.getType() == type && m.getId() != null)
                    .map(m -> new Destination(m.getId().toString(), m, true)).toList();
        }
        return List.of();
    }

    static List<Marker> stored(GPSDatabase database, MarkerType type, int playerId, String group, String order) {
        return switch (type) {
            case PRIVATE -> playerId > 0 ? database.getPrivateMarkers(playerId, order) : List.of();
            case GROUP -> group == null ? List.of() : database.getGroupMarkers(group, order);
            case GLOBAL -> database.getGlobalMarkers(order);
            case STATIC -> List.of();
        };
    }

    public List<Destination> fixed(Player p) {
        List<Destination> result = new ArrayList<>();
        add(result, p, "primary.spawn", p.getSpawnPosition64(SpawnPointType.Primary), "marker-sleep-restroom", true);
        add(result, p, "secondary.spawn", p.getSpawnPosition64(SpawnPointType.Secondary), "marker-sleep-tent", true);
        add(result, p, "tertiary.spawn", p.getSpawnPosition64(SpawnPointType.Tertiary), "marker-sleep-king-size-bed", true);
        add(result, p, "quaternary.spawn", p.getSpawnPosition64(SpawnPointType.Quaternary), "marker-sleep-sign", true);
        add(result, p, "default.spawn", p.getSpawnPosition64(SpawnPointType.Default), "marker-coast-jetty", true);
        add(result, p, "deathport", GPSEventUtils.savedPosition(p, "death-location"), "marker-sleep-rip", false);
        add(result, p, "backport", GPSEventUtils.savedPosition(p, "pre-port-location"), "marker-special-destination", false);
        return result;
    }

    private void add(List<Destination> result, Player player, String id, Vector3d pos, String icon, boolean save) {
        if (pos != null) result.add(new Destination(id, new Marker(player.getDbID(), MarkerType.STATIC, null,
                pos, t.get("tc.menu.static." + id, player), icon, 0, 0), save));
    }

    static String clean(String value) {
        return Objects.toString(value, "").replaceAll("[<>\\p{Cntrl}]", " ").trim();
    }

    // Snapshot primitives because static positions can be mutable player attributes.
    record Quote(MarkerType type, long created, double x, double y, double z, String name, long cost, String currency) {
        static Quote of(Marker marker, long cost, String currency) {
            var p = marker.getPosition();
            return new Quote(marker.getType(), marker.getType() == MarkerType.STATIC ? 0 : marker.getCreatedAt(),
                    p.x, p.y, p.z, marker.getName(), cost, cost > 0 ? currency : "");
        }
    }

    private Quote quote(Player player, Marker m) {
        var economy = GPSEconomy.getInstance();
        long amount = economy.effectiveTeleportCost(player, m.getPosition(), m.getType());
        return Quote.of(m, amount, amount > 0 ? economy.displayCurrency(economy.teleportCurrency(m.getType())) : "");
    }

    private Destination resolve(Player player, String layer, String id) {
        return destinations(player, layer).stream().filter(d -> d.id.equals(id)).findFirst().orElse(null);
    }

    public void request(Player player, Marker marker) {
        if (marker.getId() != null) request(player, key(marker.getType()), marker.getId().toString(), () -> true);
    }

    public void request(Player player, Destination destination) {
        request(player, key(destination.marker.getType()), destination.id, () -> true);
    }

    void request(Player player, String layer, String id, BooleanSupplier valid) {
        if (closed) return;
        Object ticket = new Object();
        pending.put(player, ticket);
        // Wait for the client to apply the previous modal's close before opening the native prompt.
        OZTools.runAfterModalClose(player, () -> {
            if (pending.get(player) != ticket || !valid.getAsBoolean()) return;
            Destination destination = resolve(player, layer, id);
            if (destination == null) {
                pending.remove(player);
                player.sendTextMessage(t.get("gps.travel.changed", player));
                return;
            }
            Marker marker = destination.marker;
            String denial = GPSEventUtils.teleportDenial(player, marker.getPosition(), marker.getType());
            if (denial != null) {
                pending.remove(player);
                player.sendTextMessage(denial);
                return;
            }
            Quote offered = quote(player, marker);
            String price = offered.cost > 0 ? offered.cost + " " + clean(offered.currency)
                    : t.get("gps.travel.free", player);
            String message = t.get("gps.travel.question", player).replace("PH_COST", price)
                    .replace("PH_NAME", clean(offered.name));
            player.showMessageBox(MessageBoxButtons.Yes_No, t.get("gps.travel.title", player), message, 0,
                    answer -> plugin.enqueue(() -> {
                        if (!consume(pending, player, ticket, answer) || !player.isConnected() || !valid.getAsBoolean()) return;
                        Destination current = resolve(player, layer, id);
                        if (current == null || !offered.equals(quote(player, current.marker))) {
                            player.sendTextMessage(t.get("gps.travel.changed", player));
                            return;
                        }
                        Marker fresh = current.marker;
                        GPSEventUtils.executeTeleport(player, fresh.getPosition(), fresh.getName(),
                                fresh.getType(), current.saveReturn);
                    }));
        });
    }

    static <K> boolean consume(Map<K, Object> pending, K player, Object ticket, Integer answer) {
        return pending.remove(player, ticket) && answer != null && answer == 0;
    }
}
