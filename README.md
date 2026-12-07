# OrbHud

A standalone Hytale mod providing a compact RP HUD:
- **Top-left player card:** 3D rendered player head/shoulders portrait (from the player's live `PlayerSkin`), display name, live health bar, and live armor bar.
- **Top-right status bar:** cash, bank, custom registered fields (e.g. extra currencies like Karma or Black Money), unread mail (with badge), and optional notices, anchored at the top-right and expanding leftward toward the center. Pressing **`N`** (configurable in Controls as *Notifications & Mail* via `OrbHud_ToggleNotifications`) expands the top-right panel in width and downward to reveal the interactive mail & notification list.

## Showcase

**Top-left player card**

![OrbHud top-left player card](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/7cyABSIYH1Ef.png)

**Top-right status bar (with custom Karma field)**

![OrbHud top-right status bar with custom Karma field](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/gzwEloxHKip4.png)

**Expanded mail & notifications drawer**

![OrbHud expanded mail and notifications drawer](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/sYR6qGzm7yvs.png)

## Dependencies

No other Orb mods are required at runtime. Optional dependencies:
- `Hytale:CosmeticsModule` — renders the player's live 3D head portrait (falls back to a neutral silhouette if unavailable).
- `Orbis:OrbAvatars` — automatically displays the player's active avatar name on the top-left player card and refreshes immediately when switching avatars (falls back to the account username when absent or before an avatar is active).

On join (and on `/plugin reload`), OrbHud attaches both widgets automatically—the top-right bar starts with the empty mail/notifications icons until wired to an economy or mail mod, and the top-left card tracks live health, armor, active avatar name, and appearance changes automatically.

## Build

Requires Java 25, Maven, your own Hytale server JAR at `../../Server/HytaleServer.jar` (or pass `-Dhytale.server.jar=/absolute/path/HytaleServer.jar` to Maven), and a built `OrbAvatars` JAR at `../OrbAvatars/target/OrbAvatars-0.1.0-SNAPSHOT.jar`.

```sh
make build        # test, package, and copy the JAR to ../../mods/
make package      # test and package without copying
```

Override the copy destination with `make build MODS_DIR=/path/to/mods`. `make install` is an alias for `make build`.

## Use from another mod

Add `"Orbis:OrbHud": "*"` to its manifest's `Dependencies` and compile against `sh.orbis:OrbHud` as a provided dependency; don't shade it into the consuming mod.

- **Top-right bar & inbox (`sh.orbis.orbhud.api.OrbStatusBar`):** `setBalances(playerRef, cash, bank)`, `setUnreadMail(playerRef, count)`, `setUnreadNotices(playerRef, count)`, `setInboxEntries(playerRef, entries)`, `addInboxEntry(playerRef, entry)`, `removeInboxEntry(playerRef, id)`, `openInbox`/`closeInbox`/`toggleInbox`, and matching `clear*` methods. Each call updates only its own section.
- **Custom status bar fields (`sh.orbis.orbhud.api.StatusField` + `OrbStatusBar`):** register additional fields (such as secondary currencies or status readouts) with `registerField(StatusField)`, update per-player values with `setFieldAmount` / `setFieldValue` / `clearFieldValue`, and close the returned `StatusFieldRegistration` (or call `unregisterField(id)`) on shutdown.
- **Top-left player card (`sh.orbis.orbhud.api.OrbPlayerCard`):** `setDisplayName(playerRef, name)` / `clearDisplayName(playerRef)` (e.g. to show an active `OrbAvatars` character name) and `setArmor(playerRef, ratio)` / `clearArmorOverride(playerRef)`.
- Call player-scoped methods on the player's world thread after their entity is ready.

### Example: Registering a Karma field

Place your icon at `src/main/resources/Common/UI/Custom/OrbEconomy/IconKarma.png` (with `"IncludesAssetPack": true` in your `manifest.json`), then register the field on startup and push per-player values:

```java
import sh.orbis.orbhud.api.OrbStatusBar;
import sh.orbis.orbhud.api.StatusField;
import sh.orbis.orbhud.api.StatusFieldRegistration;

private static final String KARMA_FIELD_ID = "orbeconomy:karma";

private StatusFieldRegistration karmaField;

@Override
protected void start() {
    karmaField = OrbStatusBar.registerField(
            StatusField.of(KARMA_FIELD_ID, "Karma", "UI/Custom/OrbEconomy/IconKarma.png", 10)
                    .withValueColor("#d8a4ff"));
}

// Call on the player's world thread (e.g. on PlayerReadyEvent or when karma changes):
void updatePlayerCurrencies(PlayerRef playerRef, long cash, long bank, long karma) {
    OrbStatusBar.setBalances(playerRef, cash, bank);
    OrbStatusBar.setFieldAmount(playerRef, KARMA_FIELD_ID, karma);
    // For non-numeric text, use: OrbStatusBar.setFieldValue(playerRef, KARMA_FIELD_ID, "Tier III");
    // To hide for a player, use: OrbStatusBar.clearFieldValue(playerRef, KARMA_FIELD_ID);
}

@Override
protected void shutdown() {
    if (karmaField != null) {
        karmaField.close();
    }
}
```
