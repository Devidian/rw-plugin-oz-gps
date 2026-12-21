# OmegaZirkel GPS Plugin for Rising World

Requires Rising World 0.9.4.5 and OZ Tools 0.37.0. New markers, teleport destinations and distance calculations use higher precision far from the world origin. Existing markers remain usable.

GPS interfaces now follow the selected OZ Tools UI theme.

**Build baseline:** JDK 25 (`--release 25`) and the bundled Rising World PluginAPI 0.9.4.5 JAR.

The local `erasePlayerData(int playerDbId)` API removes private markers and anonymizes the creator ID of retained group/global markers, GPS areas, and shared server pins. It is intended for the coordinated player-erasure workflow and is not exposed as an independent player action.

Main Goal for this plugin is to replace ingame teleport system with a cool gps system, were you have to visit a location atleast once before you can teleport to it.

## Features included

- Players can teleport to their spawn (fixed location)
- Players can teleport to their last death (fixed location)
- The last death position uses the packaged RIP icon in the teleport grid.
- Players can teleport back to the last position where they teleported from (fixed location)
- Admins can configure per-type teleport cooldowns for static, private, group, and global markers
- Admins can optionally require Wallet costs for teleports and marker creation
- If a marker save cannot be confirmed after a charge, the player is asked to contact an administrator before retrying. Durable payment recovery remains an open implementation task.
- Admins can optionally register GPS teleport-token currency and Shop token packages
- Admins can enforce private and group marker limits with a two-step admin override
- Admins can require total playtime before non-static GPS features become available
- Admins can optionally restrict private, group, and global marker teleports to the current sector
- Admins can optionally require players to be inside an administrator-marked GPS area to use or create markers
- Players can set a name for a gps marker
- Players can choose an icon for a gps marker
- Players can edit marker names and icons when they are allowed to manage the marker
- Players can remove gps markers with an optional confirmation dialog
- Administrators can manage globally visible Warp Marker server pins that transfer players to a configured `IP:Port` target; these pins do not use local coordinates, teleport costs, marker limits, cooldowns, or GPS-area restrictions and offer fifteen dedicated planet/moon icons per theme
- Players can create custom teleport targets
  - gps can be private, only for the user himself
  - gps can be restricted to group, players in the same group will see and manage it
  - gps can be public, everyone will have it and admins can manage it
- Player plugin settings
  - Players can choose whether the shared `/ozt` GPS entry opens the grid view or the GPS radial menu
  - Players can change marker sort order
  - Players can re-enable or disable the marker delete confirmation
- settings.<world>.json (for admins)
  - Admins can allow or disallow:
    - home teleport
    - death teleport
    - last position teleport
    - creating/using private custom teleports
    - creating/using group teleports
  - Admins can set teleport cooldowns in seconds for static, group, private, and global markers.
    - Set a cooldown value to `0` to disable it for that marker type.

## Economy and limits

Economy behavior is disabled by default. GPS remains loadable with only `rw-plugin-oz-tools`.

Optional Wallet-backed settings:

```properties
travelCostMode=disabled
travelCostCurrencyIdentifier=
travelDistanceBaseCostStatic=100
travelDistanceBaseCostPrivate=100
travelDistanceBaseCostGroup=100
travelDistanceBaseCostGlobal=100
useStaticMarkerCost=10
usePrivateMarkerCost=10
useGroupMarkerCost=10
useGlobalMarkerCost=10
enableMarkerCreateCosts=false
createPrivateMarkerCost=25
createGroupMarkerCost=75
markerCreateCostCurrencyIdentifier=
enableTeleportTokens=false
teleportTokenCurrencyIdentifier=GPSTP
teleportTokenCurrencyName=GPS Teleport Token
teleportTokenIcon=coin-gps-token
enableTeleportTokenShopOffers=false
teleportTokenShopCurrencyIdentifier=
teleportTokenPackage1Price=25
teleportTokenPackage10Price=200
teleportTokenPackage50Price=900
allowAdminOverride=false
minimumPlaytimeMinutes=15
```

`travelCostMode` supports `disabled`, `fixed`, and `distance`.
`distance` uses the base cost for the destination marker type. Cost is `ceil((Manhattan distance in chunks / 256) * base cost)`, with a minimum of 1 for different chunks and 0 within the same chunk. An old `travelDistanceCostPerBlock` value other than the former packaged default `1` is used as the initial value for any of the four new settings that are absent. The former default `1` becomes `100`; explicitly configured `1` must be set again on the new settings.
`fixed` uses the per-marker-type `use*MarkerCost` settings.
Marker limits use `maxPrivateMarkers` and `maxGroupMarkers`; `-1` means unlimited.

`minimumPlaytimeMinutes` defaults to `15` and blocks viewing, using, creating, editing, and deleting non-static markers until the player reaches the configured total playtime. Static markers remain available; `0` disables the restriction.

Admin override is two-step: `allowAdminOverride=true` enables the feature globally, and each admin must also enable the personal GPS admin override in player plugin settings. The override bypasses costs, limits, and minimum playtime. Players can hide the GPS shortcut from `/ozt` and the inventory shortcut panel in GPS player settings. Use explicit close controls until Rising World exposes custom-overlay Escape handling.

## Sector and GPS-area restrictions

`restrictPrivateMarkersToSector`, `restrictGroupMarkersToSector`, and
`restrictGlobalMarkersToSector` restrict the corresponding marker teleports to
the current 256-chunk sector. Static markers remain sector-exempt.

`requireGPSArea` restricts marker use to an administrator-marked area;
`requireGPSAreaForMarkerCreation` applies the same rule to private and group
marker creation. Administrators can mark or unmark their current area from the
GPS menu while either option is active. `staticMarkersIgnoreGPSArea=true`
(the default) keeps static markers available outside GPS areas. Disabled cards
remain visible and show the reason rather than disappearing.

## Commands

- `/gps` or `/gps open`: open the GPS radial menu.
- `/gps opengrid`: open the GPS grid view.
- `/gps status` or `/gps info`: open the shared Tools Info/Status panel.
- `/gps help`: show command help.

## Attribution

Uicons by [Flaticon]("https://www.flaticon.com/uicons")

Other icons (`icon-ki-*`) made by copilot
Other icons (`icon-gpt-*`) made by chat-gpt

## Future export route preparation

GPS exposes its global marker export through the native game route
`/plugins/oz---gps/marker?type=global`. The existing `exposeGlobalMarkers`
flag controls access. Private, group, static, and server-warp markers are never
included. `lastChange` retains cursor filtering over marker `created_at` values.
`exposeGlobalMarkers=true` controls whether the future native global-marker
route should be exposed.

## Contributor Workflow

- Review `AGENTS.md`, `PLANS.md`, `.codex/agents.toml`, and `.codex/skills/` before making structural changes.
- Verify Rising World API usage with `scripts/verify-plugin-api.sh` when adding or changing API calls.
- Run `mvn -B -DskipTests package` and `mvn -B test` before release-facing changes are merged.
- Use `RUNTIME_TESTING.md` and `scripts/docker-runtime-smoke.sh <PluginFolderName>` for runtime smoke tests when behavior changes need server validation.
- Keep `README.md` and `HISTORY.md` current and use Conventional Commit titles for commits and PRs.

## JSON-only distribution

Settings defaults (`settings.default.json`) and translations (`i18n/*.json`)
are shipped only as JSON. Legacy default and translation `.properties` files
are no longer included. Runtime settings remain world-scoped as
`settings.<world>.json`; migration of an existing `settings.properties` and
its backup remains supported. Updating the package does not delete old files
already present on the server. Use `mvn clean package` for a fresh local
package; ZIP assembly also excludes stale legacy settings and translations.

## Backlog update (2026-10-15)

Twelve new location marker motifs are available in modern and classic themes for private, group, and global markers. Their 512×512 transparent PNG assets follow the shared `docs/icons/icon-styles.md` GPS marker substyles; semantic definitions are recorded in `docs/icons/definitions.yaml` at the workspace root.

## OZ Events integration

Each event code has an `eventLogs.<code>.enabled` world setting and an administrator setting. Missing values default to enabled. The switches only control event reporting.

Event reports use the optional OZ Events provider. Install OZ Tools 0.37.0 or later before installing this plugin.
Gameplay continues when OZ Events is absent. Legacy Discord event channel and thread settings in existing world settings files are ignored. Configure the event language, retention and
optional Discord forwarding in OZ Events. Forwarding is disabled by default and
legacy settings do not enable it. Discord Connect 0.25.2 or later provides the optional threaded transport.

Existing GPS marker-name and marker-position disclosure choices are preserved when
loading older world settings. The corresponding settings now appear under Events.

Theme colors require OZ Tools 0.37.0 or later; older versions retain the original colors.

## Optional OZ Map integration

Toggle static, private, group and global GPS markers separately. GPS settings, minimum playtime and your current scope determine what you see. Administrators can limit gps:static, gps:private, gps:group and gps:global to explored areas in OZ Map.

Hover for the destination, icon, travel price and any restrictions. Click an available marker to open native GPS confirmation. Cancelling leaves your balance and cooldown unchanged. GPS checks access and the destination again before travel. If the destination or price changed, select it again. Death and return trips preserve the existing return position. GPS works without OZ Map.

## Teleport confirmation

The map, grid and radial menu use the native Rising World Yes/No dialog for every GPS trip, including spawn, death and return. It shows the destination and current cost. Only Yes authorizes travel. For editable markers, the radial menu offers Teleport, Edit and Delete according to your permissions.
Admins can control all four GPS layers in Registered map layers, including scopes unavailable to their own character. These switches only affect the map.
