package sh.orbis.orbhud.player;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Safely attaches to OrbAvatars when installed, returning {@code null} when OrbAvatars is absent
 * so OrbHud remains fully standalone.
 */
public final class OrbAvatarsBridge {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private OrbAvatarsBridge() {}

    public static AvatarNameBridge tryAttach(Consumer<PlayerRef> onAvatarActivated) {
        Objects.requireNonNull(onAvatarActivated, "onAvatarActivated");

        try {
            Class.forName(
                    "sh.orbis.orbavatars.OrbAvatarsPlugin",
                    false,
                    OrbAvatarsBridge.class.getClassLoader());
        } catch (ClassNotFoundException ignored) {
            return null;
        } catch (LinkageError error) {
            LOGGER.atWarning().withCause(error).log("Couldn't inspect OrbAvatars integration");
            return null;
        }

        try {
            return new OrbAvatarsHook(onAvatarActivated);
        } catch (LinkageError error) {
            LOGGER.atWarning()
                    .withCause(error)
                    .log("OrbAvatars is installed but its API is incompatible");
            return null;
        }
    }
}
