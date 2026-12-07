package sh.orbis.orbhud.api;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import sh.orbis.orbhud.OrbHudPlugin;

/**
 * Optional overrides for the top-left player card (for example, showing an active RP avatar name
 * or custom armor value). Call from the player's world thread.
 */
public final class OrbPlayerCard {
    private OrbPlayerCard() {}

    public static void setDisplayName(PlayerRef player, String displayName) {
        OrbHudPlugin plugin = OrbHudPlugin.instance;
        if (plugin != null && plugin.getPlayerCardService() != null) {
            plugin.getPlayerCardService().setDisplayName(player, displayName);
        }
    }

    public static void clearDisplayName(PlayerRef player) {
        setDisplayName(player, null);
    }

    /** Overrides the armor bar ratio (0.0 to 1.0). Call {@link #clearArmorOverride} to resume live armor. */
    public static void setArmor(PlayerRef player, float ratio) {
        OrbHudPlugin plugin = OrbHudPlugin.instance;
        if (plugin != null && plugin.getPlayerCardService() != null) {
            plugin.getPlayerCardService().setArmorOverride(player, ratio);
        }
    }

    public static void clearArmorOverride(PlayerRef player) {
        OrbHudPlugin plugin = OrbHudPlugin.instance;
        if (plugin != null && plugin.getPlayerCardService() != null) {
            plugin.getPlayerCardService().setArmorOverride(player, null);
        }
    }
}
