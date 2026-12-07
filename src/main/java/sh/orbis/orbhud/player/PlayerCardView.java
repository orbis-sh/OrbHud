package sh.orbis.orbhud.player;

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;

/** Display-only snapshot for the top-left player card. */
public record PlayerCardView(String displayName, float health, float armor, String portraitAssetPath) {
    public static final String FALLBACK_PORTRAIT = "UI/Custom/OrbHud/PortraitFallback.png";

    public PlayerCardView {
        displayName = displayName == null ? "" : displayName;
        health = clampRatio(health);
        armor = clampRatio(armor);
    }

    public PlayerCardView withDisplayName(String next) {
        return new PlayerCardView(next, health, armor, portraitAssetPath);
    }

    public PlayerCardView withVitals(float nextHealth, float nextArmor) {
        return new PlayerCardView(displayName, nextHealth, nextArmor, portraitAssetPath);
    }

    public PlayerCardView withPortrait(String nextPortraitPath) {
        return new PlayerCardView(displayName, health, armor, nextPortraitPath);
    }

    public void appendTo(UICommandBuilder commands) {
        commands.append("OrbHud/PlayerCard.ui");
        apply(commands);
    }

    public void apply(UICommandBuilder commands) {
        commands.set("#PlayerName.Text", displayName);
        commands.set("#HealthBar.Value", health);
        commands.set("#ArmorBar.Value", armor);
        commands.set(
                "#Portrait.AssetPath",
                portraitAssetPath == null || portraitAssetPath.isBlank()
                        ? FALLBACK_PORTRAIT
                        : portraitAssetPath);
    }

    private static float clampRatio(float value) {
        if (Float.isNaN(value) || value <= 0f) return 0f;
        if (value >= 1f) return 1f;
        return Math.round(value * 1000f) / 1000f;
    }
}
