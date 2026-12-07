package sh.orbis.orbhud.player;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.function.Consumer;
import sh.orbis.orbavatars.OrbAvatarsPlugin;
import sh.orbis.orbavatars.api.AvatarApi;

final class OrbAvatarsHook implements AvatarNameBridge {
    private final Consumer<PlayerRef> onAvatarActivated;
    private OrbAvatarsPlugin hookedPlugin;
    private AutoCloseable listenerHandle;
    private boolean closed;

    OrbAvatarsHook(Consumer<PlayerRef> onAvatarActivated) {
        this.onAvatarActivated = onAvatarActivated;
        ensureListenerAttached(OrbAvatarsPlugin.instance);
    }

    @Override
    public String resolveActiveName(Ref<EntityStore> ref, Store<EntityStore> store) {
        OrbAvatarsPlugin plugin = OrbAvatarsPlugin.instance;
        if (plugin == null) {
            return null;
        }

        ensureListenerAttached(plugin);

        AvatarApi api = plugin.getApi();
        return api == null ? null : api.getActiveAvatarName(ref, store);
    }

    @Override
    public synchronized void close() {
        closed = true;
        hookedPlugin = null;
        closeHandleQuietly();
    }

    private synchronized void ensureListenerAttached(OrbAvatarsPlugin plugin) {
        if (closed || plugin == null || plugin == hookedPlugin) {
            return;
        }

        closeHandleQuietly();
        hookedPlugin = plugin;

        AvatarApi api = plugin.getApi();
        if (api == null) {
            return;
        }

        listenerHandle =
                api.onAvatarActivated(
                        (ref, store, previous, active) -> {
                            if (ref == null || store == null || !ref.isValid()) {
                                return;
                            }
                            PlayerRef playerRef =
                                    store.getComponent(ref, PlayerRef.getComponentType());
                            if (playerRef != null) {
                                onAvatarActivated.accept(playerRef);
                            }
                        });
    }

    private void closeHandleQuietly() {
        if (listenerHandle == null) {
            return;
        }
        try {
            listenerHandle.close();
        } catch (Exception ignored) {
        }
        listenerHandle = null;
    }
}
