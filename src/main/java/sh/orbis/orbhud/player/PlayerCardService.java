package sh.orbis.orbhud.player;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import sh.orbis.orbhud.portrait.PlayerPortraitService;

/** Manages the top-left player card HUD, live vitals sync, and async head portrait updates. */
public final class PlayerCardService {
    public static final String HUD_ID = "orbis.orbhud.playercard";

    private final PlayerPortraitService portraitService;
    private volatile AvatarNameBridge avatarNameBridge;
    private final Map<UUID, String> nameOverrides = new ConcurrentHashMap<>();
    private final Map<UUID, Float> armorOverrides = new ConcurrentHashMap<>();
    private final Map<UUID, String> requestedSkinHashes = new ConcurrentHashMap<>();
    private final Map<UUID, String> resolvedPortraits = new ConcurrentHashMap<>();

    public PlayerCardService(PlayerPortraitService portraitService) {
        this.portraitService = portraitService;
    }

    public void setAvatarNameBridge(AvatarNameBridge avatarNameBridge) {
        this.avatarNameBridge = avatarNameBridge;
    }

    public void attachOrSync(PlayerRef playerRef) {
        if (playerRef == null) return;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) return;

        UUID uuid = playerRef.getUuid();
        String overrideName = nameOverrides.get(uuid);
        String avatarName = null;
        if (overrideName == null) {
            AvatarNameBridge bridge = avatarNameBridge;
            if (bridge != null) {
                avatarName = bridge.resolveActiveName(ref, store);
            }
        }
        String name = resolveDisplayName(overrideName, avatarName, playerRef.getUsername());
        float health = readLiveHealth(ref, store);
        Float armorOverride = armorOverrides.get(uuid);
        float armor = armorOverride != null ? armorOverride : readLiveArmor(ref, store);
        String portrait = resolvedPortraits.get(uuid);

        PlayerCardView next = new PlayerCardView(name, health, armor, portrait);
        applyView(playerRef, player, next);

        PlayerSkinComponent skinComp = store.getComponent(ref, PlayerSkinComponent.getComponentType());
        if (skinComp != null && skinComp.getPlayerSkin() != null) {
            requestPortraitIfChanged(playerRef, store, skinComp.getPlayerSkin());
        }
    }

    public void setDisplayName(PlayerRef playerRef, String displayName) {
        if (playerRef == null) return;
        if (displayName == null || displayName.isBlank()) {
            nameOverrides.remove(playerRef.getUuid());
        } else {
            nameOverrides.put(playerRef.getUuid(), displayName);
        }
        attachOrSync(playerRef);
    }

    public void setArmorOverride(PlayerRef playerRef, Float armorRatio) {
        if (playerRef == null) return;
        if (armorRatio == null) {
            armorOverrides.remove(playerRef.getUuid());
        } else {
            armorOverrides.put(playerRef.getUuid(), armorRatio);
        }
        attachOrSync(playerRef);
    }

    public void remove(PlayerRef playerRef) {
        if (playerRef == null) return;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref != null && ref.isValid()) {
            Player player = ref.getStore().getComponent(ref, Player.getComponentType());
            if (player != null) {
                player.getHudManager().removeCustomHud(playerRef, HUD_ID);
            }
        }
    }

    public void clearPlayer(UUID playerId) {
        if (playerId == null) return;
        nameOverrides.remove(playerId);
        armorOverrides.remove(playerId);
        requestedSkinHashes.remove(playerId);
        resolvedPortraits.remove(playerId);
        portraitService.clearPlayer(playerId);
    }

    private void requestPortraitIfChanged(
            PlayerRef playerRef, Store<EntityStore> store, PlayerSkin skin) {
        UUID uuid = playerRef.getUuid();
        String hash = PlayerPortraitService.fingerprint(skin);
        String previous = requestedSkinHashes.put(uuid, hash);
        if (hash.equals(previous)) {
            return;
        }

        World world = store.getExternalData().getWorld();
        portraitService
                .ensurePortraitForPlayer(playerRef, skin)
                .thenAccept(
                        assetPath -> {
                            if (assetPath == null || world == null) return;
                            if (!hash.equals(requestedSkinHashes.get(uuid))) return;
                            resolvedPortraits.put(uuid, assetPath);
                            world.execute(() -> attachOrSync(playerRef));
                        });
    }

    static String resolveDisplayName(String overrideName, String avatarName, String username) {
        if (overrideName != null && !overrideName.isBlank()) {
            return overrideName;
        }
        if (avatarName != null && !avatarName.isBlank()) {
            return avatarName;
        }
        return username == null ? "" : username;
    }

    private static void applyView(PlayerRef playerRef, Player player, PlayerCardView next) {
        var manager = player.getHudManager();
        CustomUIHud existing = manager.getCustomHud(HUD_ID);
        if (existing == null) {
            manager.addCustomHud(playerRef, new PlayerCardHud(playerRef, next));
        } else if (existing instanceof PlayerCardHud hud && !next.equals(hud.view)) {
            hud.view = next;
            var commands = new UICommandBuilder();
            next.apply(commands);
            hud.update(false, commands);
        }
    }

    private static float readLiveHealth(Ref<EntityStore> ref, Store<EntityStore> store) {
        EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
        if (stats == null) return 1.0f;
        EntityStatValue health = stats.get(DefaultEntityStatTypes.getHealth());
        return health != null ? health.asPercentage() : 1.0f;
    }

    private static float readLiveArmor(Ref<EntityStore> ref, Store<EntityStore> store) {
        InventoryComponent.Armor armorComp =
                store.getComponent(ref, InventoryComponent.Armor.getComponentType());
        if (armorComp == null || armorComp.getInventory() == null) return 0.0f;

        ItemContainer container = armorComp.getInventory();
        short capacity = container.getCapacity();
        if (capacity <= 0) return 0.0f;

        double total = 0.0;
        for (short slot = 0; slot < capacity; slot++) {
            ItemStack stack = container.getItemStack(slot);
            if (ItemStack.isEmpty(stack)) continue;
            double maxDur = stack.getMaxDurability();
            double ratio = maxDur > 0.0 ? Math.max(0.0, Math.min(1.0, stack.getDurability() / maxDur)) : 1.0;
            total += ratio;
        }
        return (float) (total / capacity);
    }

    private static final class PlayerCardHud extends CustomUIHud {
        private PlayerCardView view;

        private PlayerCardHud(PlayerRef player, PlayerCardView view) {
            super(player, HUD_ID);
            this.view = view;
        }

        @Override
        protected void build(UICommandBuilder commands) {
            view.appendTo(commands);
        }
    }
}
