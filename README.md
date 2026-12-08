# OrbHud

OrbHud is a standalone Hytale mod that provides API and UI primitives for building your server's own RP HUD. Use the APIs to connect your server's systems, and treat the included layout, colors, and icons as a starting point. Redesign and style the HUD to fit your server's identity.

The included HUD has three parts:

- **Top-left player card:** 3D rendered player head/shoulders portrait (from the player's live `PlayerSkin`), display name, live health bar, and live armor bar.
- **Top-right status bar:** cash, bank, custom registered fields (e.g. extra currencies like Karma or Black Money), unread mail (with badge), and optional notices, anchored at the top-right and expanding leftward toward the center. Pressing **`N`** (configurable in Controls as *Notifications & Mail* via `OrbHud_ToggleNotifications`) expands the top-right panel in width and downward to reveal the interactive mail & notification list.
- **Right-side quest tracker & journal:** tracks multiple quests across categories (**Main**, **Side**, **Bounty**, **Event**) with checklist and counted objectives right below the status bar. Pressing **`J`** (configurable in Controls as *Quest Journal* via `OrbHud_ToggleQuests`) opens the interactive quest journal to filter categories, pin quests, and toggle HUD tracking.

## Showcase

**Top-left player card**

![OrbHud top-left player card](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/7cyABSIYH1Ef.png)

**Top-right status bar (with custom Karma field)**

![OrbHud top-right status bar with custom Karma field](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/gzwEloxHKip4.png)

**Expanded mail & notifications drawer**

![OrbHud expanded mail and notifications drawer](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/sYR6qGzm7yvs.png)

**Right-side quest tracker**

![OrbHud quest tracker showing a pinned quest, a crossed-out completed objective, and progress counts](https://r2.fivemanage.com/VJdNoSHjH9jhJaSolZqCa/X7p7eQ7IZOxY.png)

## Dependencies

No other Orb mods are required at runtime. Optional dependencies:
- `Hytale:CosmeticsModule` — renders the player's live 3D head portrait (falls back to a neutral silhouette if unavailable).
- `Orbis:OrbAvatars` — automatically displays the player's active avatar name on the top-left player card and refreshes immediately when switching avatars (falls back to the account username when absent or before an avatar is active).

On join (and on `/plugin reload`), OrbHud attaches both widgets automatically—the top-right bar starts with the empty mail/notifications icons until wired to an economy or mail mod, and the top-left card tracks live health, armor, active avatar name, and appearance changes automatically.

## Use from another mod

Add `"Orbis:OrbHud": "*"` to its manifest's `Dependencies` and compile against `sh.orbis:OrbHud` as a provided dependency; don't shade it into the consuming mod.

- **Top-right bar & inbox (`sh.orbis.orbhud.api.OrbStatusBar`):** `setBalances(playerRef, cash, bank)`, `setUnreadMail(playerRef, count)`, `setUnreadNotices(playerRef, count)`, `setInboxEntries(playerRef, entries)`, `addInboxEntry(playerRef, entry)`, `removeInboxEntry(playerRef, id)`, `openInbox`/`closeInbox`/`toggleInbox`, and matching `clear*` methods. Each call updates only its own section.
- **Custom status bar fields (`sh.orbis.orbhud.api.StatusField` + `OrbStatusBar`):** register additional fields (such as secondary currencies or status readouts) with `registerField(StatusField)`, update per-player values with `setFieldAmount` / `setFieldValue` / `clearFieldValue`, and close the returned `StatusFieldRegistration` (or call `unregisterField(id)`) on shutdown.
- **Quest tracker & journal:** see the [Quest API](#quest-api) for publishing quests, updating objectives, and controlling the tracker and journal.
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

### Quest API

All quest API types are in `sh.orbis.orbhud.api`. OrbHud keeps the display state for the current session and clears it on disconnect. Keep quest progression and rewards in your own mod, and republish the player's quests once their entity is ready.

- **Quests:** `OrbQuestTracker.setQuests(playerRef, quests)` replaces the full list; `upsertQuest(playerRef, quest)` adds or replaces one entry by ID. Use `getQuests`, `removeQuest`, or `clearQuests` to read or remove entries. Full replacements also replace the tracking and pin choices on those entries; read the current entries if you want to carry those choices over.
- **Entries:** `QuestEntry.of(id, type, title, objectives)` starts tracked and unpinned. Use `withSubtitle` or `withIcon` to customize the display. The journal groups `COMBAT` under Bounty and `GATHER`, `DELIVERY`, `TALK`, `EXPLORE`, and `DAILY` under Side; `MAIN`, `SIDE`, `BOUNTY`, and `EVENT` appear in their matching groups.
- **Objectives:** use `QuestObjective.of(id, text)` for a checkbox and `QuestObjective.progress(id, text, current, target)` for a counter with a positive target. Update by quest and objective ID with `setObjectiveCompleted` or `setObjectiveProgress`. Progress is an absolute count; reaching the target completes the objective.
- **Compact tracker:** `setQuestTracked` controls whether a quest appears in the HUD; untracked quests remain in the journal. Pinning with `setQuestPinned` also enables tracking and sorts the quest ahead of unpinned quests. `setMaxVisibleQuests` sets a positive display limit (default: 3). Use `setHudVisible` or `toggleHud` to control the whole tracker and `isHudVisible` to check whether it is currently shown.
- **Journal:** `openJournal`, `closeJournal`, and `toggleJournal` control the interactive page. Opening the journal leaves any other custom page in place and returns `false` if that page is open.

#### Example: Pushing quests from a quest service

```java
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.List;
import sh.orbis.orbhud.api.OrbQuestTracker;
import sh.orbis.orbhud.api.QuestEntry;
import sh.orbis.orbhud.api.QuestObjective;

void syncPlayerQuests(PlayerRef playerRef) {
    OrbQuestTracker.setQuests(
            playerRef,
            List.of(
                    QuestEntry.main(
                                    "mail-steamer",
                                    "The Last Mail Steamer",
                                    List.of(
                                            QuestObjective.of("meet", "Check in with the chief engineer", true),
                                            QuestObjective.progress("fuel", "Load spare fuel drums", 4, 10)))
                            .withSubtitle("Pier 6")
                            .withPinned(true),
                    QuestEntry.combat(
                                    "drydock-lockdown",
                                    "Drydock Lockdown",
                                    List.of(QuestObjective.progress("raiders", "Drive off dock raiders", 2, 6)))
                            .withSubtitle("Drydock Nine"),
                    QuestEntry.explore(
                                    "fog-channel",
                                    "Chart the Fog Channel",
                                    List.of(QuestObjective.of("buoy", "Reach the outer signal buoy")))
                            .withSubtitle("Breakwater Channel")));
}

void onFuelLoaded(PlayerRef playerRef, int drumsLoaded) {
    OrbQuestTracker.setObjectiveProgress(playerRef, "mail-steamer", "fuel", drumsLoaded);
}
```
