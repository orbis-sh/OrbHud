package sh.orbis.orbhud.status;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import sh.orbis.orbhud.api.InboxEntry;
import sh.orbis.orbhud.api.StatusField;
import sh.orbis.orbhud.api.StatusFieldRegistration;
import sh.orbis.orbhud.quest.QuestService;
import sh.orbis.orbhud.status.StatusBarView.ResolvedField;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/** Manages the top-right status bar HUD and its expandable mail/notification drawer. */
public final class StatusBarService {
    private static final String HUD_ID = "orbis.orbhud.statusbar";
    private static final Map<UUID, StatusBarView> VIEWS = new ConcurrentHashMap<>();
    private static final StatusFieldRegistry FIELD_REGISTRY = new StatusFieldRegistry();

    private StatusBarService() {}

    public static StatusFieldRegistration registerField(StatusField field) {
        return FIELD_REGISTRY.register(field, StatusBarService::refreshOnlinePlayers);
    }

    public static boolean unregisterField(String fieldId) {
        boolean removed = FIELD_REGISTRY.unregister(fieldId);
        if (removed) {
            refreshOnlinePlayers();
        }
        return removed;
    }

    public static List<StatusField> getRegisteredFields() {
        return FIELD_REGISTRY.snapshot();
    }

    static void clearRegisteredFields() {
        FIELD_REGISTRY.clear();
    }

    public static void initializeIfAbsent(PlayerRef playerRef, StatusBarView initial) {
        List<StatusField> definitions = FIELD_REGISTRY.snapshot();
        if (playerRef == null || initial == null || initial.isEmpty(definitions)) {
            return;
        }
        var player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }

        StatusBarView view = VIEWS.computeIfAbsent(playerRef.getUuid(), ignored -> initial);
        if (player.getPageManager().getCustomPage() instanceof StatusDrawerPage drawer) {
            drawer.refresh(view, definitions);
            return;
        }

        syncCompactHud(playerRef, player, view, definitions);
    }

    public static void update(PlayerRef playerRef, UnaryOperator<StatusBarView> change) {
        if (playerRef == null || change == null) {
            return;
        }
        var player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }

        StatusBarView next =
                VIEWS.compute(
                        playerRef.getUuid(),
                        (ignored, current) -> {
                            StatusBarView updated =
                                    change.apply(current == null ? StatusBarView.EMPTY : current);
                            return updated == null ? StatusBarView.EMPTY : updated;
                        });

        List<StatusField> definitions = FIELD_REGISTRY.snapshot();
        if (player.getPageManager().getCustomPage() instanceof StatusDrawerPage drawer) {
            drawer.refresh(next, definitions);
            return;
        }

        syncCompactHud(playerRef, player, next, definitions);
    }

    public static boolean toggleDrawer(PlayerRef playerRef) {
        if (playerRef == null) return false;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return false;
        return toggleDrawer(ref, ref.getStore(), playerRef);
    }

    public static boolean toggleDrawer(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerRef playerRef) {
        if (ref == null || store == null || playerRef == null || !ref.isValid()) {
            return false;
        }
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) {
            return false;
        }

        CustomUIPage current = player.getPageManager().getCustomPage();
        if (current instanceof StatusDrawerPage) {
            player.getPageManager().setPage(ref, store, Page.None);
            return true;
        }
        if (current != null) {
            return false;
        }

        return openDrawerInternal(ref, store, playerRef, player);
    }

    public static boolean openDrawer(PlayerRef playerRef) {
        if (playerRef == null) return false;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return false;
        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) return false;

        CustomUIPage current = player.getPageManager().getCustomPage();
        if (current instanceof StatusDrawerPage) {
            return true;
        }
        if (current != null) {
            return false;
        }
        return openDrawerInternal(ref, store, playerRef, player);
    }

    public static void closeDrawer(PlayerRef playerRef) {
        if (playerRef == null) return;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null && player.getPageManager().getCustomPage() instanceof StatusDrawerPage) {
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

        if (player.getPageManager().getCustomPage() instanceof StatusDrawerPage drawer) {
            drawer.cancelAnimation();
            player.getPageManager().setPage(ref, store, Page.None);
        }
        player.getHudManager().removeCustomHud(playerRef, HUD_ID);
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            VIEWS.remove(playerId);
        }
    }

    static void markRead(PlayerRef playerRef, String entryId) {
        update(playerRef, view -> view.markRead(entryId));
    }

    static void dismissEntry(PlayerRef playerRef, String entryId) {
        update(playerRef, view -> view.removeEntry(entryId));
    }

    static void markAllRead(PlayerRef playerRef, InboxEntry.Kind kind) {
        update(playerRef, view -> view.markAllRead(kind));
    }

    static void onDrawerDismissed(PlayerRef playerRef, StatusDrawerPage drawer) {
        if (playerRef == null) {
            return;
        }
        Player player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }
        StatusBarView view = VIEWS.getOrDefault(playerRef.getUuid(), StatusBarView.EMPTY);
        syncCompactHud(playerRef, player, view, FIELD_REGISTRY.snapshot());
        QuestService.setCompactSuppressed(playerRef, false);
    }

    private static boolean openDrawerInternal(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerRef playerRef, Player player) {
        StatusBarView view = VIEWS.getOrDefault(playerRef.getUuid(), StatusBarView.EMPTY);
        List<StatusField> definitions = FIELD_REGISTRY.snapshot();
        QuestService.setCompactSuppressed(playerRef, true);
        player.getHudManager().removeCustomHud(playerRef, HUD_ID);
        player.getPageManager()
                .openCustomPage(ref, store, new StatusDrawerPage(playerRef, view, definitions));
        return true;
    }

    private static void refreshOnlinePlayers() {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (PlayerRef playerRef : universe.getPlayers()) {
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) {
                continue;
            }
            World world = ref.getStore().getExternalData().getWorld();
            if (world == null) {
                continue;
            }
            world.execute(
                    () -> {
                        if (playerRef.getReference() != null
                                && playerRef.getReference().isValid()) {
                            resyncPlayer(playerRef);
                        }
                    });
        }
    }

    private static void resyncPlayer(PlayerRef playerRef) {
        StatusBarView view = VIEWS.get(playerRef.getUuid());
        if (view == null) {
            return;
        }
        Player player = resolvePlayer(playerRef);
        if (player == null) {
            return;
        }
        List<StatusField> definitions = FIELD_REGISTRY.snapshot();
        if (player.getPageManager().getCustomPage() instanceof StatusDrawerPage drawer) {
            drawer.refresh(view, definitions);
            return;
        }
        syncCompactHud(playerRef, player, view, definitions);
    }

    private static void syncCompactHud(
            PlayerRef playerRef, Player player, StatusBarView view, List<StatusField> definitions) {
        var manager = player.getHudManager();
        CustomUIHud existing = manager.getCustomHud(HUD_ID);
        if (view == null || view.isEmpty(definitions)) {
            if (existing != null) {
                manager.removeCustomHud(playerRef, HUD_ID);
            }
            return;
        }

        List<ResolvedField> nextResolved = view.resolveFields(definitions);
        if (existing == null) {
            manager.addCustomHud(
                    playerRef, new StatusHud(playerRef, view, definitions, nextResolved));
        } else if (existing instanceof StatusHud hud
                && (!view.equals(hud.view) || !nextResolved.equals(hud.renderedFields))) {
            List<ResolvedField> previousResolved = hud.renderedFields;
            hud.view = view;
            hud.definitions = definitions;
            hud.renderedFields = nextResolved;
            var commands = new UICommandBuilder();
            view.apply(commands, definitions, previousResolved);
            hud.update(false, commands);
        }
    }

    private static Player resolvePlayer(PlayerRef playerRef) {
        var ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return null;
        }
        return ref.getStore().getComponent(ref, Player.getComponentType());
    }

    private static final class StatusHud extends CustomUIHud {
        private StatusBarView view;
        private List<StatusField> definitions;
        private List<ResolvedField> renderedFields;

        private StatusHud(
                PlayerRef player,
                StatusBarView view,
                List<StatusField> definitions,
                List<ResolvedField> renderedFields) {
            super(player, HUD_ID);
            this.view = view;
            this.definitions = definitions;
            this.renderedFields = renderedFields;
        }

        @Override
        protected void build(UICommandBuilder commands) {
            view.appendTo(commands, definitions);
        }
    }
}
