package sh.orbis.orbhud.player;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Optional integration bridge that resolves a player's active avatar display name. */
public interface AvatarNameBridge extends AutoCloseable {
    String resolveActiveName(Ref<EntityStore> ref, Store<EntityStore> store);

    @Override
    void close();
}
