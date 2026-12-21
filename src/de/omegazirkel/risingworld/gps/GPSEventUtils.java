package de.omegazirkel.risingworld.gps;

import de.omegazirkel.risingworld.GPS;
import de.omegazirkel.risingworld.tools.I18n;
import net.risingworld.api.Server;
import net.risingworld.api.objects.Player;
import net.risingworld.api.utils.Vector3d;
import net.risingworld.api.utils.Vector3f;

public class GPSEventUtils {
    private static PluginSettings s = PluginSettings.getInstance();

    private static I18n t() {
        return I18n.getInstance(GPS.name);
    }

    public static Vector3d savedPosition(Player player, String attribute) {
        Object value = player.getAttribute(attribute);
        if (value instanceof Vector3d position) return position;
        return value instanceof Vector3f legacy ? new Vector3d(legacy) : null;
    }

    /** Shared read-only preflight for GPS actions and map tooltips. */
    static String teleportDenial(Player uiPlayer, Vector3d pos, MarkerType type) {
        String restrictionDenialKey = GPSAreaAccessPolicy.teleportDenialKey(uiPlayer, pos, type);
        if (restrictionDenialKey != null) {
            return t().get(restrictionDenialKey, uiPlayer);
        }
        if (!GPSAccessPolicy.canUse(uiPlayer, type)) {
            return t().get("tc.gps.playtime.required", uiPlayer)
                    .replace("PH_REQUIRED_MINUTES", String.valueOf(GPSAccessPolicy.requiredMinutes()))
                    .replace("PH_REMAINING_MINUTES", String.valueOf(GPSAccessPolicy.remainingMinutes(uiPlayer)));
        }
        boolean canLeaveArea = (boolean) uiPlayer.getPermissionValue("area_canleave", true);

        if (!canLeaveArea) {
            return t().get("tc.gps.cant.leave", uiPlayer);
        }
        int cooldownRemaining = TeleportCooldowns.remainingSeconds(uiPlayer, type);
        if (cooldownRemaining > 0) {
            return t().get("tc.gps.cooldown.active", uiPlayer)
                    .replace("PH_SECONDS", String.valueOf(cooldownRemaining))
                    .replace("PH_MARKER_TYPE", t().get(TeleportCooldowns.displayTypeKey(type), uiPlayer));
        }
        return null;
    }

    public static boolean executeTeleport(Player uiPlayer, Vector3d pos, String label, MarkerType type) {
        return executeTeleport(uiPlayer, pos, label, type, true);
    }

    public static boolean executeTeleport(Player uiPlayer, Vector3d pos, String label, MarkerType type,
            boolean saveLastPosition) {
        String denial = teleportDenial(uiPlayer, pos, type);
        if (denial != null) {
            uiPlayer.sendTextMessage(denial);
            return false;
        }
        GPSEconomy economy = GPSEconomy.getInstance();
        if (economy != null) {
            GPSEconomy.EconomyResult charge = economy.chargeTeleport(uiPlayer, pos, type, label);
            if (!charge.success()) {
                uiPlayer.sendTextMessage(t().get("tc.gps.economy.failed", uiPlayer)
                        .replace("PH_MESSAGE", charge.message()));
                return false;
            }
            if (!charge.message().isBlank()) {
                uiPlayer.sendTextMessage(t().get("tc.gps.cost.charged", uiPlayer)
                        .replace("PH_COST", charge.message()));
            }
        }
        if (saveLastPosition)
            uiPlayer.setAttribute("pre-port-location", uiPlayer.getPosition64());
        uiPlayer.setPosition(pos);
        TeleportCooldowns.recordUse(uiPlayer, type);
        switch (type) {
            case GLOBAL:
                GPSEventUtils.onGlobalGPSEvent(uiPlayer, label, pos);
                break;
            case GROUP:
                GPSEventUtils.onGroupGPSEvent(uiPlayer, label, pos);
                break;
            case PRIVATE:
                GPSEventUtils.onPrivateGPSEvent(uiPlayer, label, pos);
                break;
            case STATIC:
                GPSEventUtils.onStaticGPSEvent(uiPlayer, label, pos);
                break;
            default:
                break;
        }
        return true;
    }

    public static void onStaticGPSEvent(Player p, String gpsName, Vector3d targetPos) {
        p.sendTextMessage(t().get("tc.gps.static", p).replace("PH_GPS_NAME", gpsName));
        String staticMsgKey = "tc.discord.gps.static.event";
        if (!s.eventIncludeMarkerName && !s.eventIncludeMarkerPosition) {
            staticMsgKey = "tc.discord.gps.static.event.no.details";
        } else if (!s.eventIncludeMarkerName) {
            staticMsgKey = "tc.discord.gps.static.event.pos.only";
        } else if (!s.eventIncludeMarkerPosition) {
            staticMsgKey = "tc.discord.gps.static.event.name.only";
        }

        String eventKey = staticMsgKey;
        s.eventLogs.publish("teleport.static", () -> de.omegazirkel.risingworld.tools.bridge.AuditEvent.create(p,
                de.omegazirkel.risingworld.tools.bridge.EventMessage.localized(t(), eventKey, java.util.Map.of(
                        "PH_PLAYER_NAME", p.getName(), "PH_GPS_NAME", gpsName,
                        "PH_GPS_POS", targetPos.toString())),
                "teleport.static", "oz-gps", "teleport"));
    }

    public static void onPrivateGPSEvent(Player p, String gpsName, Vector3d targetPos) {
        p.sendTextMessage(
                t().get("tc.gps.private", p).replace("PH_GPS_NAME", gpsName));
        notifyTeleportObservers(p, MarkerType.PRIVATE);
        String msgKey = "tc.discord.gps.private.event";
        if (!s.eventIncludeMarkerName && !s.eventIncludeMarkerPosition) {
            msgKey = "tc.discord.gps.private.event.no.details";
        } else if (!s.eventIncludeMarkerName) {
            msgKey = "tc.discord.gps.private.event.pos.only";
        } else if (!s.eventIncludeMarkerPosition) {
            msgKey = "tc.discord.gps.private.event.name.only";
        }

        String eventKey = msgKey;
        s.eventLogs.publish("teleport.private", () -> de.omegazirkel.risingworld.tools.bridge.AuditEvent.create(p,
                de.omegazirkel.risingworld.tools.bridge.EventMessage.localized(t(), eventKey, java.util.Map.of(
                        "PH_PLAYER_NAME", p.getName(), "PH_GPS_NAME", gpsName,
                        "PH_GPS_POS", targetPos.toString())),
                "teleport.private", "oz-gps", "teleport"));
    }

    public static void onGroupGPSEvent(Player p, String gpsName, Vector3d targetPos) {
        p.sendTextMessage(t().get("tc.gps.group", p).replace("PH_GPS_NAME", gpsName));
        notifyTeleportObservers(p, MarkerType.GROUP);
        String groupMsgKey = "tc.discord.gps.group.event";
        if (!s.eventIncludeMarkerName && !s.eventIncludeMarkerPosition) {
            groupMsgKey = "tc.discord.gps.group.event.no.details";
        } else if (!s.eventIncludeMarkerName) {
            groupMsgKey = "tc.discord.gps.group.event.pos.only";
        } else if (!s.eventIncludeMarkerPosition) {
            groupMsgKey = "tc.discord.gps.group.event.name.only";
        }
        String eventKey = groupMsgKey;
        s.eventLogs.publish("teleport.group", () -> de.omegazirkel.risingworld.tools.bridge.AuditEvent.create(p,
                de.omegazirkel.risingworld.tools.bridge.EventMessage.localized(t(), eventKey, java.util.Map.of(
                        "PH_PLAYER_NAME", p.getName(), "PH_GPS_NAME", gpsName,
                        "PH_GPS_POS", targetPos.toString())),
                "teleport.group", "oz-gps", "teleport"));
    }

    public static void onGlobalGPSEvent(Player p, String gpsName, Vector3d targetPos) {
        p.sendTextMessage(t().get("tc.gps.global", p).replace("PH_GPS_NAME", gpsName));
        notifyTeleportObservers(p, MarkerType.GLOBAL);
        String globalMsgKey = "tc.discord.gps.global.event";
        if (!s.eventIncludeMarkerName && !s.eventIncludeMarkerPosition) {
            globalMsgKey = "tc.discord.gps.global.event.no.details";
        } else if (!s.eventIncludeMarkerName) {
            globalMsgKey = "tc.discord.gps.global.event.pos.only";
        } else if (!s.eventIncludeMarkerPosition) {
            globalMsgKey = "tc.discord.gps.global.event.name.only";
        }
        String eventKey = globalMsgKey;
        s.eventLogs.publish("teleport.global", () -> de.omegazirkel.risingworld.tools.bridge.AuditEvent.create(p,
                de.omegazirkel.risingworld.tools.bridge.EventMessage.localized(t(), eventKey, java.util.Map.of(
                        "PH_PLAYER_NAME", p.getName(), "PH_GPS_NAME", gpsName,
                        "PH_GPS_POS", targetPos.toString())),
                "teleport.global", "oz-gps", "teleport"));
    }

    private static void notifyTeleportObservers(Player teleporter, MarkerType type) {
        for (Player observer : Server.getAllPlayers()) {
            if (observer == null || !observer.isConnected() || observer.getDbID() == teleporter.getDbID()
                    || !observer.isAdmin() || !GPSPlayerPreferences.observesTeleports(observer, type)) continue;
            observer.sendTextMessage(t().get("tc.gps.teleport.observed", observer)
                    .replace("PH_PLAYER_NAME", teleporter.getName())
                    .replace("PH_MARKER_TYPE", t().get(TeleportCooldowns.displayTypeKey(type), observer)));
        }
    }
}
