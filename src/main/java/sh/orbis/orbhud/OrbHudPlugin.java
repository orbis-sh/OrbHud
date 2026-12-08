package sh.orbis.orbhud;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.nio.file.Path;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import sh.orbis.orbhud.player.AvatarNameBridge;
import sh.orbis.orbhud.player.OrbAvatarsBridge;
import sh.orbis.orbhud.player.PlayerCardService;
import sh.orbis.orbhud.portrait.PlayerPortraitService;
import sh.orbis.orbhud.quest.QuestHudCommand;
import sh.orbis.orbhud.quest.QuestService;
import sh.orbis.orbhud.status.StatusBarService;
import sh.orbis.orbhud.status.StatusBarView;

public final class OrbHudPlugin extends JavaPlugin {
    public static final String ACTION_TOGGLE_NOTIFICATIONS = "OrbHud_ToggleNotifications";
    public static final String ACTION_TOGGLE_QUESTS = "OrbHud_ToggleQuests";
    public static OrbHudPlugin instance;

    private PlayerPortraitService portraitService;
    private PlayerCardService playerCardService;
    private AvatarNameBridge avatarNameBridge;
    private ScheduledFuture<?> syncTask;

    public OrbHudPlugin(JavaPluginInit init) {
        super(init);
        instance = this;
    }

    public PlayerCardService getPlayerCardService() {
        return playerCardService;
    }

    @Override
    protected void setup() {
        Path cacheDir = getDataDirectory().resolve("portrait-cache");
        String packName = getManifest().getGroup() + ":" + getManifest().getName();
        this.portraitService = new PlayerPortraitService(cacheDir, packName);
        this.portraitService.preloadCachedPortraits();
        this.playerCardService = new PlayerCardService(portraitService);

        getCommandRegistry().registerCommand(new QuestHudCommand());

        getEventRegistry()
                .registerGlobal(
                        PlayerReadyEvent.class,
                        event -> {
                            Ref<EntityStore> ref = event.getPlayerRef();
                            Store<EntityStore> store = ref.getStore();
                            PlayerRef playerRef =
                                    store.getComponent(ref, PlayerRef.getComponentType());
                            if (playerRef == null) {
                                return;
                            }
                            attachAll(playerRef);
                        });

        getEventRegistry()
                .register(
                        PlayerInputActionEvent.Started.class,
                        ACTION_TOGGLE_NOTIFICATIONS,
                        event -> {
                            Ref<EntityStore> ref = event.getPlayerRef();
                            if (ref == null || !ref.isValid()) {
                                return;
                            }
                            StatusBarService.toggleDrawer(
                                    ref, ref.getStore(), event.getPlayerRefComponent());
                        });

        getEventRegistry()
                .register(
                        PlayerInputActionEvent.Started.class,
                        ACTION_TOGGLE_QUESTS,
                        event -> {
                            Ref<EntityStore> ref = event.getPlayerRef();
                            if (ref == null || !ref.isValid()) {
                                return;
                            }
                            QuestService.toggleJournal(
                                    ref, ref.getStore(), event.getPlayerRefComponent());
                        });

        getEventRegistry()
                .register(
                        PlayerDisconnectEvent.class,
                        event -> {
                            if (event.getPlayerRef() != null) {
                                var playerId = event.getPlayerRef().getUuid();
                                playerCardService.clearPlayer(playerId);
                                StatusBarService.clearPlayer(playerId);
                                QuestService.clearPlayer(playerId);
                            }
                        });
    }

    @Override
    protected void start() {
        avatarNameBridge = OrbAvatarsBridge.tryAttach(playerCardService::attachOrSync);
        playerCardService.setAvatarNameBridge(avatarNameBridge);

        forEachOnlinePlayer(this::attachAll);

        syncTask =
                HytaleServer.get()
                        .getTaskScheduler()
                        .scheduleAtFixedRate(
                                () -> forEachOnlinePlayer(playerCardService::attachOrSync),
                                400,
                                400,
                                TimeUnit.MILLISECONDS);
    }

    @Override
    protected void shutdown() {
        if (syncTask != null) {
            syncTask.cancel(false);
            syncTask = null;
        }
        if (playerCardService != null) {
            playerCardService.setAvatarNameBridge(null);
        }
        if (avatarNameBridge != null) {
            avatarNameBridge.close();
            avatarNameBridge = null;
        }
        forEachOnlinePlayer(
                playerRef -> {
                    StatusBarService.remove(playerRef);
                    QuestService.remove(playerRef);
                    if (playerCardService != null) {
                        playerCardService.remove(playerRef);
                    }
                });
        if (portraitService != null) {
            portraitService.shutdown();
        }
        if (instance == this) {
            instance = null;
        }
    }

    private void attachAll(PlayerRef playerRef) {
        StatusBarService.initializeIfAbsent(playerRef, StatusBarView.DEFAULT);
        playerCardService.attachOrSync(playerRef);
    }

    private static void forEachOnlinePlayer(java.util.function.Consumer<PlayerRef> action) {
        Universe universe = Universe.get();
        if (universe == null) return;
        for (PlayerRef playerRef : universe.getPlayers()) {
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) continue;
            World world = ref.getStore().getExternalData().getWorld();
            if (world == null) continue;
            world.execute(
                    () -> {
                        if (playerRef.getReference() != null && playerRef.getReference().isValid()) {
                            action.accept(playerRef);
                        }
                    });
        }
    }
}
