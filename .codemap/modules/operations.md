# Teleport, cooldowns, economy and user interface
<!-- codemap-id: rw-plugin-oz-gps/operations -->

## Responsibility

Teleport, cooldowns, economy and user interface. Wallet and Shop integrations are optional bridges. Review permissions and cooldown behavior before changing teleport paths.

## Source and tests

- [`TeleportCooldowns`](../../src/de/omegazirkel/risingworld/gps/TeleportCooldowns.java)
- [`GPSEconomy`](../../src/de/omegazirkel/risingworld/gps/GPSEconomy.java)
- [`TeleportConfirmation`](../../src/de/omegazirkel/risingworld/gps/TeleportConfirmation.java) handles native confirmation, live destination lookup and single-use replies for all GPS views.
- [`WalletBridge`](../../src/de/omegazirkel/risingworld/gps/WalletBridge.java)
- [`ShopBridge`](../../src/de/omegazirkel/risingworld/gps/ShopBridge.java)

See the [repository index](../README.md) for lifecycle, build and cross-repository dependencies.
