package de.omegazirkel.risingworld.gps;

import java.util.*;
import de.omegazirkel.risingworld.GPS;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.bridge.MapLayers;
import de.omegazirkel.risingworld.tools.bridge.MapLayers.*;
import net.risingworld.api.objects.Player;
import net.risingworld.api.utils.Vector3d;

/** Viewer-scoped GPS lookup. Only GPS can open a confirmation or charge for a trip. */
public final class GpsMapProvider implements Provider {
    private final I18n t;
    private final TeleportConfirmation travel = PluginGUI.getInstance().travel();
    private Source source;

    private GpsMapProvider(I18n translations) { t = translations; }

    public static AutoCloseable register(GPS gps, I18n translations) {
        var provider = new GpsMapProvider(translations);
        provider.source = MapLayers.register(gps, "gps", provider);
        return provider.source;
    }

    static int color(MarkerType type) {
        return switch (type) {
            case STATIC -> 0xFFD54FFF;
            case PRIVATE -> 0x59C1FFFF;
            case GROUP -> 0x72ED8BFF;
            case GLOBAL -> 0xFF799AFF;
        };
    }

    private Layer descriptor(Player player, MarkerType type) {
        return new Layer(TeleportConfirmation.key(type), t.get(TeleportCooldowns.displayTypeKey(type), player),
                Visibility.ALWAYS_VISIBLE);
    }

    @Override public List<Layer> registeredLayers(Player admin) {
        return Arrays.stream(MarkerType.values()).map(type -> descriptor(admin, type)).toList();
    }

    @Override public List<Layer> layers(Player player) {
        return Arrays.stream(MarkerType.values()).filter(type -> travel.available(player, type))
                .map(type -> descriptor(player, type)).toList();
    }

    static boolean inside(Viewport view, Vector3d pos) {
        return pos != null && Double.isFinite(pos.y) && pos.x >= view.minX() && pos.x < view.maxX()
                && pos.z >= view.minZ() && pos.z < view.maxZ();
    }

    @Override public List<Element> elements(Player player, String layer, Viewport view) {
        List<Element> result = new ArrayList<>();
        var economy = GPSEconomy.getInstance();
        WalletBridge.BalanceInfo funds = null;
        for (var destination : travel.destinations(player, layer)) {
            Marker m = destination.marker();
            var pos = m.getPosition();
            if (!inside(view, pos)) continue;
            String icon = PluginGUI.markerKeys.contains(m.getIcon()) ? m.getIcon() : "marker-forest-default";
            String text = TeleportConfirmation.clean(m.getName()) + " · " + t.get("gps.tooltip.icon." + icon, player);
            String denial = GPSEventUtils.teleportDenial(player, pos, m.getType());
            long cost = economy.effectiveTeleportCost(player, pos, m.getType());
            if (cost > 0) {
                String currency = economy.teleportCurrency(m.getType());
                text += "\n" + t.get("tc.gps.cost.label", player).replace("PH_COST", economy.costLabel(cost, currency));
                if (denial == null) {
                    if (funds == null) funds = economy.travelBalance(player, m.getType());
                    if (!funds.success()) denial = t.get("gps.map.wallet", player);
                    else if (funds.balance() < cost) denial = t.get("gps.map.funds", player);
                }
            }
            if (denial != null) text += "\n" + denial;
            result.add(new Element(destination.id(), new Point(pos.x, pos.z), color(m.getType()), icon, text, denial == null));
        }
        return result;
    }

    @Override public void activate(Player player, String layer, String id) {
        long version = source.version();
        travel.request(player, layer, id, () -> source.current(version));
    }
}
