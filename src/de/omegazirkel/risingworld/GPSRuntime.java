package de.omegazirkel.risingworld;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

import de.omegazirkel.risingworld.gps.DiscordConnect;
import de.omegazirkel.risingworld.gps.GPSEconomy;
import de.omegazirkel.risingworld.gps.GPSDatabase;
import de.omegazirkel.risingworld.gps.GpsMapProvider;
import de.omegazirkel.risingworld.gps.GPSPluginInfoStatusProvider;
import de.omegazirkel.risingworld.gps.GPSPlayerPreferences;
import de.omegazirkel.risingworld.gps.PluginGUI;
import de.omegazirkel.risingworld.gps.PluginSettings;
import de.omegazirkel.risingworld.gps.exports.GpsMarkerExportService;
import de.omegazirkel.risingworld.gps.web.GpsGlobalMarkerRoute;
import de.omegazirkel.risingworld.gps.ui.GPSPlayerPluginData;
import de.omegazirkel.risingworld.gps.ui.GPSPlayerPluginSettings;
import de.omegazirkel.risingworld.tools.Colors;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.OZLogger;
import de.omegazirkel.risingworld.tools.PlayerSettings;
import de.omegazirkel.risingworld.tools.db.SQLiteConnectionFactory;
import de.omegazirkel.risingworld.tools.settings.PlayerPluginAdminSettings;
import de.omegazirkel.risingworld.tools.ui.AssetManager;
import de.omegazirkel.risingworld.tools.ui.MenuItem;
import de.omegazirkel.risingworld.tools.ui.PlayerPluginSettingsOverlay;
import de.omegazirkel.risingworld.tools.ui.PluginInfoStatusProviders;
import de.omegazirkel.risingworld.tools.ui.PluginMenuManager;
import de.omegazirkel.risingworld.tools.ui.PluginShortcutVisibility;
import de.omegazirkel.risingworld.tools.privacy.PlayerErasureService;
import net.risingworld.api.Plugin;
import net.risingworld.api.events.player.PlayerCommandEvent;
import net.risingworld.api.events.player.PlayerDeathEvent;
import net.risingworld.api.events.player.PlayerSpawnEvent;
import net.risingworld.api.objects.Player;

class GPSRuntime extends Plugin {
    private PlayerErasureService.Registration erasureRegistration;
	static final String pluginCMD = "gps";
	static final Colors c = Colors.getInstance();
	private static I18n t = null;
	private static PluginSettings s = null;
	private static PluginGUI gui;
	public static String name;
	public static Connection db;
	public static PlayerSettings ps;
	private static final String WEBSERVER_MARKER_ROUTE = "marker";
	private GpsGlobalMarkerRoute webserverMarkerRoute;
    private AutoCloseable mapLayers;

	public static OZLogger logger() {
		return OZLogger.getInstance("OZ.GPS");
	}

	/** Called by the local player-erasure coordinator before shared settings are removed. */
	public boolean erasePlayerData(int playerDbId) {
		GPSDatabase database = GPSDatabase.getInstance();
		if (database == null || ps == null || !database.erasePlayerData(playerDbId)) return false;
		ps.erasePlayer(playerDbId);
		return true;
	}

	@Override
	public void onEnable() {
        erasureRegistration = PlayerErasureService.register("gps", request -> erasePlayerData(request.playerDbId()));
		name = this.getDescription("name");
			s = PluginSettings.getInstance((GPS) this);
		t = I18n.getInstance(this);
		s.initSettings();
		db = SQLiteConnectionFactory.open(this);
		ps = new PlayerSettings(db);
		GPSDatabase.getInstance(db);
		registerWebserverMarkerRoute();
		gui = PluginGUI.getInstance(this);
		// Load Plugin Menu into Main Plugin Menu
		PluginMenuManager
				.registerPluginMenu(
						new MenuItem(name, "oz-gps", "GPS", (Player p) -> {
							GPSPlayerPreferences.load(p);
							gui.openPreferredEntry(p);
						}));
		PluginShortcutVisibility.register(name, GPSPlayerPreferences::shortcutVisible);
		// connect plugins
		DiscordConnect.init(this);
		GPSEconomy.init(this, s);
        try {
            mapLayers = GpsMapProvider.register((GPS) this, t);
            logger().info("Registered GPS map layers");
        } catch (LinkageError | RuntimeException unavailable) {
            logger().warn("Optional GPS map unavailable " + unavailable);
        }

		// register plugin settings
		PlayerPluginSettingsOverlay.registerPlayerPluginSettings(new GPSPlayerPluginSettings(getDescription("version")));
		PlayerPluginSettingsOverlay.registerPlayerPluginData(new GPSPlayerPluginData(getDescription("version")));
		PlayerPluginSettingsOverlay.registerPlayerPluginAdminSettings(
				new PlayerPluginAdminSettings(name, getDescription("version"), () -> s.adminSettingsEntries(),
						s::initSettings));
			PluginInfoStatusProviders.registerProvider(
					new GPSPluginInfoStatusProvider((GPS) this, getDescription("version")));

		logger().info("✅ " + this.getName() + " Plugin is enabled version:" + this.getDescription("version"));
	}

	@Override
	public void onDisable() {
        if (gui != null && gui.travel() != null) gui.travel().close();
        if (mapLayers != null) {
            try { mapLayers.close(); }
            catch (Exception | LinkageError failure) { logger().warn("GPS map cleanup failed " + failure); }
            mapLayers = null;
        }
        if (erasureRegistration != null) erasureRegistration.close();
		if (webserverMarkerRoute != null) {
			unregisterWebserverHandler(WEBSERVER_MARKER_ROUTE);
			webserverMarkerRoute = null;
		}
		if (name != null) {
			PluginShortcutVisibility.unregister(name);
			PluginInfoStatusProviders.unregisterProvider(name);
		}
		if (db != null) {
			try {
				db.close();
			} catch (SQLException ex) {
				logger().error("Failed to close GPS database connection: " + ex.getMessage());
			}
		}
	}

	private void registerWebserverMarkerRoute() {
		webserverMarkerRoute = new GpsGlobalMarkerRoute(() -> s.exposeGlobalMarkers, lastChange -> {
			try {
				return new GpsMarkerExportService(db).exportGlobalMarkers(lastChange);
			} catch (SQLException ex) {
				throw new IllegalStateException(ex);
			}
		});
		registerWebserverHandler(WEBSERVER_MARKER_ROUTE, webserverMarkerRoute);
		logger().info("Native GPS global-marker route registered at /" + WEBSERVER_MARKER_ROUTE);
	}

	public void onSettingsChanged(Path settingsPath) {
		s.initSettings(settingsPath.toString());
		if (GPSEconomy.getInstance() != null) {
			GPSEconomy.getInstance().updateSettings(s);
		}
	}

	public void onPlayerCommand(PlayerCommandEvent event) {
		Player player = event.getPlayer();
		String lang = de.omegazirkel.risingworld.OZTools.getPlayerLanguage(player);
		String commandLine = event.getCommand();

		String[] cmdParts = commandLine.split(" ", 2);
		String command = cmdParts[0];

		if (command.equals("/" + pluginCMD)) {
			// Invalid number of arguments (0)
			if (cmdParts.length < 2) {
				gui.openMainMenu(player);
				return;
			}
			String option = cmdParts[1];
			switch (option) {
				case "info":
				case "status":
					PluginInfoStatusProviders.show(player, name);
					break;
				case "help":
					String helpMessage = t.get("tc.cmd.help", player).replaceAll("PH_PLUGIN_CMD", pluginCMD);
					player.sendTextMessage(c.okay + this.getName() + ":> " + c.endTag + helpMessage);
					break;
				case "open":
					gui.openMainMenu(player);
					break;
				case "opengrid":
					gui.openGridView(player);
					break;
				case "sortasc":
					GPSPlayerPreferences.setMarkerSortOrder(player, "ASC");
					player.sendTextMessage(
							t.get("tc.msg.sort.order.changed", player).replace("PH_SORT_ORDER", "ASC"));
					break;
				case "sortdesc":
					GPSPlayerPreferences.setMarkerSortOrder(player, "DESC");
					player.sendTextMessage(
							t.get("tc.msg.sort.order.changed", player).replace("PH_SORT_ORDER", "DESC"));
					break;
				default:
					player.sendTextMessage(t.get("tc.err.cmd.unknown").replace("PH_PLUGIN_CMD", pluginCMD));
					break;
			}
		}
	}

	public void onPlayerSpawnEvent(PlayerSpawnEvent event) {
		Player player = event.getPlayer();

		GPSPlayerPreferences.load(player);

		if (s.enableWelcomeMessage) {
			// Player player = event.getPlayer();
			String lang = de.omegazirkel.risingworld.OZTools.getPlayerLanguage(player);
			player.sendTextMessage(t.get("tc.msg.plugin.welcome", lang)
					.replace("PH_PLUGIN_NAME", getDescription("name"))
					.replace("PH_PLUGIN_CMD", pluginCMD)
					.replace("PH_PLUGIN_VERSION", getDescription("version")));
		}
		if (player.isAdmin() && (s.enableTeleportTokens || !s.travelCostMode.equals("disabled")
				|| s.enableMarkerCreateCosts)) {
			if (GPSEconomy.getInstance() != null && !GPSEconomy.getInstance().walletAvailable()) {
				player.sendTextMessage(c.warning + "OZ - GPS economy features require OZ - Wallet.");
			}
		}
	}

	public void onPlayerDeathEvent(PlayerDeathEvent event) {
		Player player = event.getPlayer();

		player.setAttribute("death-location", event.getDeathPosition());
	}

}
