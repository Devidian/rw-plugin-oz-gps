package de.omegazirkel.risingworld.gps;

import de.omegazirkel.risingworld.GPS;
import de.omegazirkel.risingworld.tools.I18n;
import net.risingworld.api.Plugin;
import net.risingworld.api.objects.Player;
import net.risingworld.api.utils.Utils.ChunkUtils;
import net.risingworld.api.utils.Vector2i;
import net.risingworld.api.utils.Vector3d;
import net.risingworld.api.utils.Vector3i;

public class GPSEconomy {
    private static final String PLUGIN_IDENTIFIER = "OZ - GPS";
    private static final int SECTOR_SIZE_CHUNKS = 256;
    private static GPSEconomy instance;

    private final WalletBridge wallet;
    private final ShopBridge shop;
    private PluginSettings settings;

    private GPSEconomy(Plugin plugin, PluginSettings settings) {
        this.wallet = new WalletBridge(plugin);
        this.shop = new ShopBridge(plugin, wallet);
        this.settings = settings;
    }

    public static GPSEconomy init(Plugin plugin, PluginSettings settings) {
        instance = new GPSEconomy(plugin, settings);
        instance.refreshIntegrations();
        return instance;
    }

    public static GPSEconomy getInstance() {
        return instance;
    }

    public void updateSettings(PluginSettings settings) {
        this.settings = settings;
        refreshIntegrations();
    }

    public void refreshIntegrations() {
        if (wallet.isAvailable() && settings.enableTeleportTokens) {
            WalletBridge.WalletCallResult result = wallet.registerCurrency(settings.teleportTokenCurrencyIdentifier,
                    settings.teleportTokenCurrencyName, settings.teleportTokenIcon, PLUGIN_IDENTIFIER);
            if (!result.success()) {
                GPS.logger().warn("Could not register GPS teleport token currency: " + result.message());
            }
        }
        shop.registerTokenOffers(settings);
    }

    public boolean walletAvailable() {
        return wallet.isAvailable();
    }

    public boolean shopAvailable() {
        return shop.isAvailable();
    }

    public boolean hasAdminOverride(Player player) {
        return settings.allowAdminOverride
                && player != null
                && player.isAdmin()
                && GPSPlayerPreferences.adminOverride(player);
    }

    public long teleportCost(Player player, Vector3d targetPosition, MarkerType type) {
        if (settings.travelCostMode == null || settings.travelCostMode.equalsIgnoreCase("disabled")) {
            return 0L;
        }
        if (settings.travelCostMode.equalsIgnoreCase("fixed")) {
            return fixedUseCost(type);
        }
        if (settings.travelCostMode.equalsIgnoreCase("distance")) {
            return distanceCost(player, targetPosition, type);
        }
        return 0L;
    }

    public String teleportCurrency(MarkerType type) {
        return settings.travelCostCurrencyIdentifier;
    }

    long effectiveTeleportCost(Player player, Vector3d target, MarkerType type) {
        return hasAdminOverride(player) ? 0L : teleportCost(player, target, type);
    }

    WalletBridge.BalanceInfo travelBalance(Player player, MarkerType type) {
        return wallet.balance(player.getDbID(), teleportCurrency(type));
    }

    public EconomyResult chargeTeleport(Player player, Vector3d targetPosition, MarkerType type, String label) {
        long cost = effectiveTeleportCost(player, targetPosition, type);
        if (cost <= 0) {
            return EconomyResult.ok("");
        }
        if (!wallet.isAvailable()) {
            return EconomyResult.fail("OZ - Wallet is required for GPS travel costs.");
        }
        WalletBridge.WalletCallResult result = wallet.withdraw(player.getDbID(), cost,
                "GPS teleport: " + label, teleportCurrency(type), PLUGIN_IDENTIFIER);
        return result.success() ? EconomyResult.ok(costLabel(cost, teleportCurrency(type)))
                : EconomyResult.fail(result.message());
    }

    public long markerCreateCost(MarkerType type) {
        if (!settings.enableMarkerCreateCosts) {
            return 0L;
        }
        return switch (type) {
            case PRIVATE -> settings.createPrivateMarkerCost;
            case GROUP -> settings.createGroupMarkerCost;
            case GLOBAL, STATIC -> 0L;
        };
    }

    public EconomyResult chargeMarkerCreation(Player player, MarkerType type) {
        long cost = markerCreateCost(type);
        if (cost <= 0 || hasAdminOverride(player)) {
            return EconomyResult.ok("");
        }
        if (!wallet.isAvailable()) {
            return EconomyResult.fail("OZ - Wallet is required for GPS marker creation costs.");
        }
        WalletBridge.WalletCallResult result = wallet.withdraw(player.getDbID(), cost,
                "GPS marker creation: " + type, settings.markerCreateCostCurrencyIdentifier, PLUGIN_IDENTIFIER);
        return result.success() ? EconomyResult.ok(costLabel(cost, settings.markerCreateCostCurrencyIdentifier))
                : EconomyResult.fail(result.message());
    }

    /** Saves a marker through the same path for both player-facing overlays. */
    public EconomyResult createMarker(Player player, Marker marker) {
        GPSDatabase database = GPSDatabase.getInstance();
        long cost = markerCreateCost(marker.getType());
        if (cost <= 0 || hasAdminOverride(player)) {
            return database.saveMarkerResult(marker) ? EconomyResult.ok("")
                    : EconomyResult.fail(I18n.getInstance(GPS.name).get("tc.gps.marker.save_failed", player));
        }
        if (!wallet.isAvailable()) return EconomyResult.fail("OZ - Wallet is required for GPS marker creation costs.");
        String configuredCurrency = settings.markerCreateCostCurrencyIdentifier;
        String currency = configuredCurrency == null || configuredCurrency.isBlank()
                ? wallet.defaultCurrencyIdentifier() : configuredCurrency;
        if (currency == null || currency.isBlank()) return EconomyResult.fail("GPS marker currency is unavailable.");
        MarkerPurchase.Result result = MarkerPurchase.create(database, marker, cost, currency,
                id -> wallet.withdraw(player.getDbID(), cost, "GPS marker creation: " + marker.getType() + " [" + id + "]",
                        currency, PLUGIN_IDENTIFIER),
                id -> wallet.deposit(player.getDbID(), cost, "GPS marker creation refund [" + id + "]",
                        currency, PLUGIN_IDENTIFIER));
        return switch (result.status()) {
            case CREATED -> EconomyResult.ok(costLabel(cost, currency));
            case DEBIT_REJECTED -> EconomyResult.fail(result.message());
            case SAVE_REFUNDED -> EconomyResult.fail(I18n.getInstance(GPS.name).get("tc.gps.marker.save_refunded", player));
            case REVIEW_REQUIRED -> EconomyResult.fail(I18n.getInstance(GPS.name).get("tc.gps.marker.save_failed", player));
        };
    }

    public int markerLimit(MarkerType type) {
        return switch (type) {
            case PRIVATE -> settings.maxPrivateMarkers;
            case GROUP -> settings.maxGroupMarkers;
            case GLOBAL, STATIC -> -1;
        };
    }

    public boolean markerLimitReached(Player player, MarkerType type) {
        if (hasAdminOverride(player)) {
            return false;
        }
        int limit = markerLimit(type);
        if (limit < 0) {
            return false;
        }
        return markerCount(player, type) >= limit;
    }

    public String costLabel(long cost, String currencyIdentifier) {
        if (cost <= 0) {
            return "";
        }
        return cost + " " + displayCurrency(currencyIdentifier);
    }

    public String displayCurrency(String currencyIdentifier) {
        if (currencyIdentifier != null && !currencyIdentifier.isBlank()) {
            return currencyIdentifier;
        }
        String defaultCurrency = wallet.defaultCurrencyIdentifier();
        return defaultCurrency == null ? "" : defaultCurrency;
    }

    public int markerCount(Player player, MarkerType type) {
        return switch (type) {
            case PRIVATE -> GPSDatabase.getInstance().countPrivateMarkers(player.getDbID());
            case GROUP -> GPSDatabase.getInstance().countGroupMarkers(player.getPermissionGroup());
            case GLOBAL, STATIC -> 0;
        };
    }

    private long fixedUseCost(MarkerType type) {
        return switch (type) {
            case STATIC -> settings.useStaticMarkerCost;
            case PRIVATE -> settings.usePrivateMarkerCost;
            case GROUP -> settings.useGroupMarkerCost;
            case GLOBAL -> settings.useGlobalMarkerCost;
        };
    }

    private long distanceCost(Player player, Vector3d targetPosition, MarkerType type) {
        int baseCost = switch (type) {
            case STATIC -> settings.travelDistanceBaseCostStatic;
            case PRIVATE -> settings.travelDistanceBaseCostPrivate;
            case GROUP -> settings.travelDistanceBaseCostGroup;
            case GLOBAL -> settings.travelDistanceBaseCostGlobal;
        };
        if (player == null || targetPosition == null || baseCost <= 0) {
            return 0L;
        }
        Vector3i source = player.getChunkPosition();
        if (source == null) {
            source = ChunkUtils.getChunkPosition(player.getPosition64());
        }
        Vector3i target = ChunkUtils.getChunkPosition(targetPosition);
        if (source == null || target == null) {
            return 0L;
        }
        long chunkDistance = Math.abs((long) source.x - target.x) + Math.abs((long) source.z - target.z);
        if (chunkDistance == 0L) return 0L;
        return Math.max(1L, (long) Math.ceil((chunkDistance / (double) SECTOR_SIZE_CHUNKS) * baseCost));
    }

    private static int sectorCoordinate(int chunkCoordinate) {
        return Math.floorDiv(chunkCoordinate, SECTOR_SIZE_CHUNKS);
    }

    public record EconomyResult(boolean success, String message) {
        public static EconomyResult ok(String message) {
            return new EconomyResult(true, message);
        }

        public static EconomyResult fail(String message) {
            return new EconomyResult(false, message == null || message.isBlank() ? "GPS economy action failed." : message);
        }
    }
}
