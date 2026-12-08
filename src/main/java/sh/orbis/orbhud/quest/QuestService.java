package sh.orbis.orbhud.quest;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import sh.orbis.orbhud.api.QuestEntry;
import sh.orbis.orbhud.api.QuestObjective;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

public final class QuestService {
    private static final String HUD_ID = "orbis.orbhud.questtracker";
    private static final Map<UUID, QuestTrackerView> VIEWS = new ConcurrentHashMap<>();
    private static final Set<UUID> HIDDEN_HUD = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> SUPPRESSED_COMPACT = ConcurrentHashMap.newKeySet();

    private QuestService() {}

    public static List<QuestEntry> getQuests(PlayerRef playerRef) {
        if (playerRef == null) {
            return List.of();
        }
        return VIEWS.getOrDefault(playerRef.getUuid(), QuestTrackerView.EMPTY).quests();
    }

    public static void update(PlayerRef playerRef, UnaryOperator<QuestTrackerView> change) {
        if (playerRef == null || change == null) {
            return;
        }

        Player player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }

        QuestTrackerView next =
                VIEWS.compute(
                        playerRef.getUuid(),
                        (ignored, current) -> {
                            QuestTrackerView updated =
                                    change.apply(
                                            current == null ? QuestTrackerView.EMPTY : current);
                            return updated == null ? QuestTrackerView.EMPTY : updated;
                        });

        if (player.getPageManager().getCustomPage() instanceof QuestJournalPage journal) {
            journal.refresh(next);
            return;
        }

        syncCompactHud(playerRef, player, next);
    }

    public static boolean isHudVisible(PlayerRef playerRef) {
        if (playerRef == null) {
            return false;
        }

        Player player = resolvePlayer(playerRef);
        return player != null && player.getHudManager().getCustomHud(HUD_ID) != null;
    }

    public static void setHudVisible(PlayerRef playerRef, boolean visible) {
        if (playerRef == null) {
            return;
        }

        UUID playerId = playerRef.getUuid();

        if (visible) {
            HIDDEN_HUD.remove(playerId);
        } else {
            HIDDEN_HUD.add(playerId);
        }

        Player player = resolvePlayer(playerRef);

        if (player == null) {
            return;
        }

        if (player.getPageManager().getCustomPage() instanceof QuestJournalPage) {
            return;
        }

        syncCompactHud(playerRef, player, VIEWS.getOrDefault(playerId, QuestTrackerView.EMPTY));
    }

    public static boolean toggleHud(PlayerRef playerRef) {
        if (playerRef == null) {
            return false;
        }
        boolean show = !isHudVisible(playerRef);
        setHudVisible(playerRef, show);
        return isHudVisible(playerRef);
    }

    public static void setCompactSuppressed(PlayerRef playerRef, boolean suppressed) {
        if (playerRef == null) {
            return;
        }

        UUID playerId = playerRef.getUuid();
        if (suppressed) {
            SUPPRESSED_COMPACT.add(playerId);
        } else {
            SUPPRESSED_COMPACT.remove(playerId);
        }

        Player player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }

        if (player.getPageManager().getCustomPage() instanceof QuestJournalPage) {
            return;
        }

        syncCompactHud(playerRef, player, VIEWS.getOrDefault(playerId, QuestTrackerView.EMPTY));
    }

    public static boolean toggleJournal(PlayerRef playerRef) {
        if (playerRef == null) return false;

        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return false;

        return toggleJournal(ref, ref.getStore(), playerRef);
    }

    public static boolean toggleJournal(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerRef playerRef) {
        if (ref == null || store == null || playerRef == null || !ref.isValid()) {
            return false;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) {
            return false;
        }

        CustomUIPage current = player.getPageManager().getCustomPage();
        if (current instanceof QuestJournalPage) {
            player.getPageManager().setPage(ref, store, Page.None);
            return true;
        }

        if (current != null) {
            return false;
        }

        return openJournalInternal(ref, store, playerRef, player);
    }

    public static boolean openJournal(PlayerRef playerRef) {
        if (playerRef == null) return false;
        Ref<EntityStore> ref = playerRef.getReference();

        if (ref == null || !ref.isValid()) return false;

        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) return false;

        CustomUIPage current = player.getPageManager().getCustomPage();
        if (current instanceof QuestJournalPage) {
            return true;
        }

        if (current != null) {
            return false;
        }

        return openJournalInternal(ref, store, playerRef, player);
    }

    public static void closeJournal(PlayerRef playerRef) {
        if (playerRef == null) return;

        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;

        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null && player.getPageManager().getCustomPage() instanceof QuestJournalPage) {
            player.getPageManager().setPage(ref, store, Page.None);
        }
    }

    public static void remove(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }

        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }

        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) {
            return;
        }

        if (player.getPageManager().getCustomPage() instanceof QuestJournalPage) {
            player.getPageManager().setPage(ref, store, Page.None);
        }

        player.getHudManager().removeCustomHud(playerRef, HUD_ID);
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            VIEWS.remove(playerId);
            HIDDEN_HUD.remove(playerId);
            SUPPRESSED_COMPACT.remove(playerId);
        }
    }

    public static List<QuestEntry> sampleQuests() {
        return List.of(
                QuestEntry.main(
                                "sample-main",
                                "The Last Mail Steamer",
                                List.of(
                                        QuestObjective.of(
                                                "meet", "Check in with the chief engineer", true),
                                        QuestObjective.progress(
                                                "fuel", "Load spare fuel drums", 4, 10)))
                        .withSubtitle("Pier 6")
                        .withPinned(true),
                QuestEntry.combat(
                                "sample-combat",
                                "Drydock Lockdown",
                                List.of(
                                        QuestObjective.progress(
                                                "raiders", "Drive off dock raiders", 2, 6)))
                        .withSubtitle("Drydock Nine"),
                QuestEntry.explore(
                                "sample-explore",
                                "Chart the Fog Channel",
                                List.of(QuestObjective.of("buoy", "Reach the outer signal buoy")))
                        .withSubtitle("Breakwater Channel"));
    }

    static void toggleTracked(PlayerRef playerRef, String questId) {
        update(playerRef, view -> view.toggleTracked(questId));
    }

    static void togglePinned(PlayerRef playerRef, String questId) {
        update(playerRef, view -> view.togglePinned(questId));
    }

    static void onJournalDismissed(PlayerRef playerRef) {
        if (playerRef == null) {
            return;
        }
        Player player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }
        QuestTrackerView view = VIEWS.getOrDefault(playerRef.getUuid(), QuestTrackerView.EMPTY);
        syncCompactHud(playerRef, player, view);
    }

    private static boolean openJournalInternal(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerRef playerRef, Player player) {
        QuestTrackerView view = VIEWS.getOrDefault(playerRef.getUuid(), QuestTrackerView.EMPTY);
        player.getHudManager().removeCustomHud(playerRef, HUD_ID);
        player.getPageManager().openCustomPage(ref, store, new QuestJournalPage(playerRef, view));
        return true;
    }

    private static void syncCompactHud(PlayerRef playerRef, Player player, QuestTrackerView view) {
        var manager = player.getHudManager();
        CustomUIHud existing = manager.getCustomHud(HUD_ID);
        UUID playerId = playerRef.getUuid();
        boolean shouldShow =
                view != null
                        && view.hasVisibleQuests()
                        && !HIDDEN_HUD.contains(playerId)
                        && !SUPPRESSED_COMPACT.contains(playerId);

        if (!shouldShow) {
            if (existing != null) {
                manager.removeCustomHud(playerRef, HUD_ID);
            }
            return;
        }

        if (existing == null) {
            manager.addCustomHud(playerRef, new QuestHud(playerRef, view));
        } else if (existing instanceof QuestHud hud && !view.equals(hud.view)) {
            hud.view = view;
            var commands = new UICommandBuilder();
            view.apply(commands, true);
            hud.update(false, commands);
        }
    }

    private static Player resolvePlayer(PlayerRef playerRef) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return null;
        }
        return ref.getStore().getComponent(ref, Player.getComponentType());
    }

    private static final class QuestHud extends CustomUIHud {
        private QuestTrackerView view;

        private QuestHud(PlayerRef player, QuestTrackerView view) {
            super(player, HUD_ID);
            this.view = view;
        }

        @Override
        protected void build(UICommandBuilder commands) {
            view.appendTo(commands);
        }
    }
}
