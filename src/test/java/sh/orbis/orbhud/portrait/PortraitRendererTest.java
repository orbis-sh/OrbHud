package sh.orbis.orbhud.portrait;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hypixel.hytale.protocol.PlayerSkin;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import sh.orbis.orbhud.portrait.PortraitRenderer.Layer;

class PortraitRendererTest {
    @Test
    void fingerprintChangesWhenHeadCosmeticsChange() {
        PlayerSkin a = new PlayerSkin();
        a.bodyCharacteristic = "Default.11";
        a.face = "Face_Neutral";
        a.eyes = "Medium_Eyes.Brown";
        a.haircut = "Morning.BrownDark";

        PlayerSkin b = new PlayerSkin(a);
        assertEquals(PlayerPortraitService.fingerprint(a), PlayerPortraitService.fingerprint(b));

        b.haircut = "Bangs.Red";
        assertNotEquals(PlayerPortraitService.fingerprint(a), PlayerPortraitService.fingerprint(b));
    }

    @Test
    void rendersMultiLayerPlayerHeadFromAssetsZip() throws Exception {
        Path assetsZip = Path.of("../../Assets.zip");
        Assumptions.assumeTrue(Files.isRegularFile(assetsZip), "Assets.zip not available");

        try (ZipFile zip = new ZipFile(assetsZip.toFile())) {
            BlockyModel player = BlockyModel.parse(readZip(zip, "Common/Characters/Player.blockymodel"));
            BlockyModel face =
                    BlockyModel.parse(
                            readZip(zip, "Common/Characters/Body_Attachments/Faces/Player_Face_Detached.blockymodel"));
            BlockyModel eyes =
                    BlockyModel.parse(readZip(zip, "Common/Characters/Body_Attachments/Eyes/Eyes.blockymodel"));
            BlockyModel mouth =
                    BlockyModel.parse(readZip(zip, "Common/Characters/Body_Attachments/Mouths/Mouth1.blockymodel"));
            BlockyModel hair =
                    BlockyModel.parse(readZip(zip, "Common/Characters/Haircuts/Morning.blockymodel"));

            BufferedImage skinLut = readImage(zip, "Common/TintGradients/Skin_Tones/08.png");
            BufferedImage eyeLut = readImage(zip, "Common/TintGradients/Eyes/Brown.png");
            BufferedImage hairLut = readImage(zip, "Common/TintGradients/Hair/Copper.png");

            BufferedImage bodyTex =
                    GradientTinter.apply(
                            readImage(zip, "Common/Characters/Player_Textures/Player_Greyscale.png"),
                            skinLut);
            BufferedImage faceTex =
                    GradientTinter.apply(
                            readImage(zip, "Common/Characters/Body_Attachments/Faces/Faces_Detached_Textures/Face.png"),
                            skinLut);
            BufferedImage eyesTex =
                    GradientTinter.apply(
                            readImage(zip, "Common/Characters/Body_Attachments/Eyes/Eyes_Textures/Greyscale.png"),
                            eyeLut);
            BufferedImage mouthTex =
                    GradientTinter.apply(
                            readImage(zip, "Common/Characters/Body_Attachments/Mouths/Mouth1_Textures/Default_Greyscale.png"),
                            skinLut);
            BufferedImage hairTex =
                    GradientTinter.apply(
                            readImage(zip, "Common/Characters/Haircuts/Morning_Greyscale.png"),
                            hairLut);

            BufferedImage portrait =
                    PortraitRenderer.renderPortrait(
                            List.of(
                                    new Layer(player, bodyTex, 0.0, Set.of("Chest", "Head", "Neck", "R-Arm", "L-Arm")),
                                    new Layer(face, faceTex, 0.25),
                                    new Layer(eyes, eyesTex, 0.42),
                                    new Layer(mouth, mouthTex, 0.54),
                                    new Layer(hair, hairTex, 0.66)),
                            player.computeSkeleton(),
                            128);

            assertNotNull(portrait);
            int opaquePixels = 0;
            for (int y = 0; y < portrait.getHeight(); y++) {
                for (int x = 0; x < portrait.getWidth(); x++) {
                    if (((portrait.getRGB(x, y) >>> 24) & 0xFF) > 200) {
                        opaquePixels++;
                    }
                }
            }
            assertTrue(opaquePixels > 4000, "Expected filled bust portrait, got " + opaquePixels);

            Path preview = Path.of("/tmp/opencode/portrait_preview.png");
            Files.createDirectories(preview.getParent());
            ImageIO.write(portrait, "PNG", preview.toFile());
        }
    }

    private static byte[] readZip(ZipFile zip, String path) throws Exception {
        ZipEntry entry = zip.getEntry(path);
        assertNotNull(entry, "Missing entry in Assets.zip: " + path);
        try (var in = zip.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    private static BufferedImage readImage(ZipFile zip, String path) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(readZip(zip, path)));
    }
}
