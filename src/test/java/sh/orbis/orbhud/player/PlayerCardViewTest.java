package sh.orbis.orbhud.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import java.util.Arrays;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.junit.jupiter.api.Test;

class PlayerCardViewTest {
    @Test
    void clampsVitalsAndUsesFallbackPortraitWhenUnset() {
        var view = new PlayerCardView("Rowan", 1.5f, -0.25f, null);
        assertEquals(1.0f, view.health());
        assertEquals(0.0f, view.armor());

        var commands = new UICommandBuilder();
        view.appendTo(commands);

        String assetPath = commands.getCommands()[0].text;
        assertEquals("OrbHud/PlayerCard.ui", assetPath);
        assertNotNull(getClass().getResource("/Common/UI/Custom/" + assetPath));
        assertEquals("Rowan", valueAt(commands, "#PlayerName.Text").asString().getValue());
        assertEquals(1.0, valueAt(commands, "#HealthBar.Value").asDouble().getValue(), 1e-4);
        assertEquals(0.0, valueAt(commands, "#ArmorBar.Value").asDouble().getValue(), 1e-4);
        assertEquals(
                PlayerCardView.FALLBACK_PORTRAIT,
                valueAt(commands, "#Portrait.AssetPath").asString().getValue());
    }

    @Test
    void setsResolvedPortraitAssetPath() {
        var view = new PlayerCardView("Rowan", 0.72f, 0.5f, "UI/Custom/OrbHud/Portraits/abc123.png");
        var commands = new UICommandBuilder();
        view.apply(commands);

        assertEquals(0.72, valueAt(commands, "#HealthBar.Value").asDouble().getValue(), 1e-3);
        assertEquals(0.5, valueAt(commands, "#ArmorBar.Value").asDouble().getValue(), 1e-3);
        assertEquals(
                "UI/Custom/OrbHud/Portraits/abc123.png",
                valueAt(commands, "#Portrait.AssetPath").asString().getValue());
    }

    @Test
    void displayNamePrecedencePrefersOverrideThenAvatarThenUsername() {
        assertEquals("Custom", PlayerCardService.resolveDisplayName("Custom", "Mira", "chip"));
        assertEquals("Mira", PlayerCardService.resolveDisplayName(null, "Mira", "chip"));
        assertEquals("Mira", PlayerCardService.resolveDisplayName("   ", "Mira", "chip"));
        assertEquals("chip", PlayerCardService.resolveDisplayName(null, null, "chip"));
        assertEquals("chip", PlayerCardService.resolveDisplayName(null, "  ", "chip"));
        assertEquals("", PlayerCardService.resolveDisplayName(null, null, null));
    }

    @Test
    void avatarsBridgeSafelyHandlesMissingRuntimePluginInstance() {
        AvatarNameBridge bridge = OrbAvatarsBridge.tryAttach(playerRef -> {});
        assertNotNull(bridge);
        assertNull(bridge.resolveActiveName(null, null));
        bridge.close();
        bridge.close();
    }

    private static BsonValue valueAt(UICommandBuilder commands, String selector) {
        return Arrays.stream(commands.getCommands())
                .filter(command -> selector.equals(command.selector))
                .map(command -> BsonDocument.parse(command.data).get("0"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing selector: " + selector));
    }
}
