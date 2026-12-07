package sh.orbis.orbhud.portrait;

import com.hypixel.hytale.common.util.ArrayUtil;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.setup.AssetFinalize;
import com.hypixel.hytale.protocol.packets.setup.AssetInitialize;
import com.hypixel.hytale.protocol.packets.setup.AssetPart;
import com.hypixel.hytale.server.core.asset.common.CommonAsset;
import com.hypixel.hytale.server.core.asset.common.CommonAssetModule;
import com.hypixel.hytale.server.core.asset.common.CommonAssetRegistry;
import com.hypixel.hytale.server.core.asset.common.asset.FileCommonAsset;
import com.hypixel.hytale.server.core.cosmetics.CosmeticRegistry;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkin.PlayerSkinPartId;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinGradientSet;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPart;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPart.HeadAccessoryType;
import com.hypixel.hytale.server.core.cosmetics.PlayerSkinPartTexture;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import sh.orbis.orbhud.portrait.BlockyModel.BoneTransform;
import sh.orbis.orbhud.portrait.PortraitRenderer.Layer;

/**
 * Renders, caches, and delivers 3D head-and-shoulders PNG portraits for live PlayerSkins.
 */
public final class PlayerPortraitService {
    public static final String RENDERER_VERSION = "v1";
    public static final String ASSET_PREFIX = "UI/Custom/OrbHud/Portraits/";
    public static final String PLAYER_MODEL_ASSET = "Characters/Player.blockymodel";

    private static final Set<String> UPPER_BODY_NODES =
            Set.of("Chest", "Head", "Neck", "R-Arm", "L-Arm");

    @FunctionalInterface
    public interface AssetSource {
        byte[] read(String commonRelativePath);
    }

    public record PortraitAsset(String hash, String assetPath, Path cacheFile, byte[] pngBytes) {}

    private final Path cacheDir;
    private final String packName;
    private final ExecutorService executor;
    private final Map<String, PortraitAsset> renderedCache = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<PortraitAsset>> inFlight = new ConcurrentHashMap<>();
    private final Set<String> registeredCommonAssets = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<String>> sentToPlayers = new ConcurrentHashMap<>();
    private final Map<String, BlockyModel> modelCache = new ConcurrentHashMap<>();
    private final Map<String, BufferedImage> imageCache = new ConcurrentHashMap<>();

    public PlayerPortraitService(Path cacheDir, String packName) {
        this.cacheDir = cacheDir;
        this.packName = packName;
        this.executor =
                Executors.newFixedThreadPool(
                        2,
                        runnable -> {
                            Thread t = new Thread(runnable, "OrbHud-PortraitRenderer");
                            t.setDaemon(true);
                            return t;
                        });
    }

    public void preloadCachedPortraits() {
        if (!Files.isDirectory(cacheDir)) {
            return;
        }
        try (var stream = Files.list(cacheDir)) {
            stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".png"))
                    .forEach(
                            file -> {
                                String fileName = file.getFileName().toString();
                                String hash = fileName.substring(0, fileName.length() - 4);
                                try {
                                    byte[] bytes = Files.readAllBytes(file);
                                    if (bytes.length == 0) return;
                                    String assetPath = ASSET_PREFIX + fileName;
                                    PortraitAsset asset = new PortraitAsset(hash, assetPath, file, bytes);
                                    renderedCache.put(hash, asset);
                                    if (registeredCommonAssets.add(hash)) {
                                        CommonAssetRegistry.addCommonAsset(
                                                packName, new FileCommonAsset(file, assetPath, bytes));
                                    }
                                } catch (IOException ignored) {
                                }
                            });
        } catch (IOException ignored) {
        }
    }

    public void shutdown() {
        executor.shutdownNow();
        sentToPlayers.clear();
    }

    public void clearPlayer(UUID playerId) {
        if (playerId != null) {
            sentToPlayers.remove(playerId);
        }
    }

    public static String fingerprint(PlayerSkin skin) {
        if (skin == null) return "none";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            update(md, RENDERER_VERSION);
            update(md, skin.bodyCharacteristic);
            update(md, skin.face);
            update(md, skin.skinFeature);
            update(md, skin.ears);
            update(md, skin.eyes);
            update(md, skin.eyebrows);
            update(md, skin.mouth);
            update(md, skin.facialHair);
            update(md, skin.haircut);
            update(md, skin.earAccessory);
            update(md, skin.faceAccessory);
            update(md, skin.headAccessory);
            update(md, skin.undertop);
            update(md, skin.overtop);
            return HexFormat.of().formatHex(md.digest()).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Ensures the player's portrait is rendered, registered, and delivered to their client.
     * Returns the common asset path (e.g. {@code UI/Custom/OrbHud/Portraits/<hash>.png}) or null.
     */
    public CompletableFuture<String> ensurePortraitForPlayer(PlayerRef playerRef, PlayerSkin skin) {
        if (playerRef == null || skin == null) {
            return CompletableFuture.completedFuture(null);
        }
        CosmeticsModule cosmetics = CosmeticsModule.get();
        if (cosmetics == null || cosmetics.getRegistry() == null) {
            return CompletableFuture.completedFuture(null);
        }

        PlayerSkin snapshot = new PlayerSkin(skin);
        String hash = fingerprint(snapshot);
        CosmeticRegistry registry = cosmetics.getRegistry();

        CompletableFuture<PortraitAsset> future =
                getOrRenderAsync(hash, snapshot, registry, PlayerPortraitService::readCommonAsset);

        return future.thenApply(
                asset -> {
                    if (asset == null) {
                        return null;
                    }
                    deliverToPlayer(playerRef, asset);
                    return asset.assetPath();
                });
    }

    private CompletableFuture<PortraitAsset> getOrRenderAsync(
            String hash, PlayerSkin skin, CosmeticRegistry registry, AssetSource source) {
        PortraitAsset existing = renderedCache.get(hash);
        if (existing != null) {
            return CompletableFuture.completedFuture(existing);
        }

        return inFlight.computeIfAbsent(
                hash,
                key ->
                        CompletableFuture.supplyAsync(
                                        () -> renderOrLoadCached(key, skin, registry, source),
                                        executor)
                                .whenComplete(
                                        (asset, err) -> {
                                            inFlight.remove(key);
                                            if (asset != null && err == null) {
                                                renderedCache.put(key, asset);
                                            }
                                        }));
    }

    private PortraitAsset renderOrLoadCached(
            String hash, PlayerSkin skin, CosmeticRegistry registry, AssetSource source) {
        Path file = cacheDir.resolve(hash + ".png");
        String assetPath = ASSET_PREFIX + hash + ".png";

        try {
            if (Files.isRegularFile(file)) {
                byte[] bytes = Files.readAllBytes(file);
                if (bytes.length > 0) {
                    return new PortraitAsset(hash, assetPath, file, bytes);
                }
            }

            BufferedImage rendered = renderSkin(skin, registry, source, PortraitRenderer.DEFAULT_SIZE);
            if (rendered == null) {
                return null;
            }
            byte[] pngBytes = PortraitRenderer.toPngBytes(rendered);
            Files.createDirectories(cacheDir);
            Path tmp = cacheDir.resolve(hash + ".png.tmp");
            Files.write(tmp, pngBytes);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return new PortraitAsset(hash, assetPath, file, pngBytes);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void deliverToPlayer(PlayerRef playerRef, PortraitAsset asset) {
        CommonAssetModule assetModule = CommonAssetModule.get();
        if (assetModule == null) {
            return;
        }

        FileCommonAsset commonAsset =
                new FileCommonAsset(asset.cacheFile(), asset.assetPath(), asset.pngBytes());
        if (registeredCommonAssets.add(asset.hash())) {
            CommonAssetRegistry.addCommonAsset(packName, commonAsset);
        }

        Set<String> delivered =
                sentToPlayers.computeIfAbsent(playerRef.getUuid(), id -> ConcurrentHashMap.newKeySet());
        PacketHandler handler = playerRef.getPacketHandler();
        if (delivered.add(asset.hash()) && handler != null) {
            byte[] bytes = asset.pngBytes();
            byte[][] chunks = ArrayUtil.split(bytes, CommonAssetModule.MAX_FRAME);
            ToClientPacket[] packets = new ToClientPacket[2 + chunks.length];
            packets[0] = new AssetInitialize(commonAsset.toPacket(), bytes.length);
            for (int i = 0; i < chunks.length; i++) {
                packets[1 + i] = new AssetPart(chunks[i]);
            }
            packets[packets.length - 1] = new AssetFinalize();
            handler.write(packets);
        }
    }

    /** Renders a bust portrait from a PlayerSkin using the given registry and asset source. */
    public BufferedImage renderSkin(
            PlayerSkin skin, CosmeticRegistry registry, AssetSource source, int size) {
        BlockyModel playerModel = loadModel(PLAYER_MODEL_ASSET, source);
        if (playerModel == null) {
            return null;
        }
        Map<String, BoneTransform> skeleton = playerModel.computeSkeleton();

        PlayerSkinPartId bodyId = parsePartId(skin.bodyCharacteristic);
        String skinTone = bodyId != null ? bodyId.textureId : null;
        String hairColor = extractTextureId(skin.haircut);

        List<Layer> layers = new ArrayList<>();

        PlayerSkinPart bodyPart = lookupPart(registry.getBodyCharacteristics(), bodyId, true);
        BufferedImage bodyTex =
                resolvePartTexture(bodyPart, bodyId, skinTone, null, registry.getGradientSets(), source);
        if (bodyTex != null) {
            BlockyModel baseModel =
                    bodyPart != null && bodyPart.getModel() != null
                            ? loadModel(bodyPart.getModel(), source)
                            : playerModel;
            if (baseModel != null) {
                layers.add(new Layer(baseModel, bodyTex, 0.0, UPPER_BODY_NODES));
            }
        }

        addPartLayer(layers, registry.getUndertops(), skin.undertop, skinTone, hairColor, registry, source, 0.10, false);
        addPartLayer(layers, registry.getOvertops(), skin.overtop, skinTone, hairColor, registry, source, 0.18, false);

        addPartLayer(layers, registry.getFaces(), skin.face, skinTone, hairColor, registry, source, 0.25, true);
        addPartLayer(layers, registry.getSkinFeatures(), skin.skinFeature, skinTone, hairColor, registry, source, 0.30, false);
        addPartLayer(layers, registry.getEars(), skin.ears, skinTone, hairColor, registry, source, 0.35, true);
        addPartLayer(layers, registry.getEyes(), skin.eyes, skinTone, hairColor, registry, source, 0.42, true);
        addPartLayer(layers, registry.getEyebrows(), skin.eyebrows, skinTone, hairColor, registry, source, 0.48, false);
        addPartLayer(layers, registry.getMouths(), skin.mouth, skinTone, hairColor, registry, source, 0.54, true);
        addPartLayer(layers, registry.getFacialHairs(), skin.facialHair, skinTone, hairColor, registry, source, 0.60, false);

        PlayerSkinPartId headAccId = parsePartId(skin.headAccessory);
        PlayerSkinPart headAccPart = lookupPart(registry.getHeadAccessories(), headAccId, false);
        HeadAccessoryType hatType =
                headAccPart != null ? headAccPart.getHeadAccessoryType() : HeadAccessoryType.Simple;

        if (hatType != HeadAccessoryType.FullyCovering) {
            addHairLayer(layers, registry, skin.haircut, hatType, skinTone, hairColor, source, 0.66);
        }

        addPartLayer(layers, registry.getEarAccessories(), skin.earAccessory, skinTone, hairColor, registry, source, 0.72, false);
        addPartLayer(layers, registry.getFaceAccessories(), skin.faceAccessory, skinTone, hairColor, registry, source, 0.78, false);
        addPartLayer(layers, registry.getHeadAccessories(), skin.headAccessory, skinTone, hairColor, registry, source, 0.84, false);

        return PortraitRenderer.renderPortrait(layers, skeleton, size);
    }

    private void addHairLayer(
            List<Layer> layers,
            CosmeticRegistry registry,
            String rawHaircut,
            HeadAccessoryType hatType,
            String skinTone,
            String hairColor,
            AssetSource source,
            double depthBias) {
        PlayerSkinPartId partId = parsePartId(rawHaircut);
        if (partId == null) return;
        PlayerSkinPart part = lookupPart(registry.getHaircuts(), partId, false);
        if (part == null) return;

        if (hatType == HeadAccessoryType.HalfCovering && part.doesRequireGenericHaircut() && part.getHairType() != null) {
            String genericId = "Generic" + part.getHairType().name();
            PlayerSkinPart generic = registry.getHaircuts().get(genericId);
            if (generic != null) {
                part = generic;
            }
        }

        addResolvedLayer(layers, part, partId, skinTone, hairColor, registry.getGradientSets(), source, depthBias);
    }

    private void addPartLayer(
            List<Layer> layers,
            Map<String, PlayerSkinPart> partMap,
            String rawValue,
            String skinTone,
            String hairColor,
            CosmeticRegistry registry,
            AssetSource source,
            double depthBias,
            boolean allowDefaultFallback) {
        if (partMap == null || (rawValue == null && !allowDefaultFallback)) return;
        PlayerSkinPartId partId = parsePartId(rawValue);
        PlayerSkinPart part = lookupPart(partMap, partId, allowDefaultFallback);
        if (part == null) return;
        addResolvedLayer(layers, part, partId, skinTone, hairColor, registry.getGradientSets(), source, depthBias);
    }

    private void addResolvedLayer(
            List<Layer> layers,
            PlayerSkinPart part,
            PlayerSkinPartId partId,
            String skinTone,
            String hairColor,
            Map<String, PlayerSkinGradientSet> gradientSets,
            AssetSource source,
            double depthBias) {
        PlayerSkinPart.Variant variant = resolveVariant(part, partId);
        String modelPath = variant != null && variant.getModel() != null ? variant.getModel() : part.getModel();
        if (modelPath == null || modelPath.isBlank()) return;

        BlockyModel model = loadModel(modelPath, source);
        if (model == null) return;

        BufferedImage texture =
                resolvePartTexture(part, partId, skinTone, hairColor, gradientSets, source);
        if (texture == null) return;

        layers.add(new Layer(model, texture, depthBias));
    }

    private BufferedImage resolvePartTexture(
            PlayerSkinPart part,
            PlayerSkinPartId partId,
            String skinTone,
            String hairColor,
            Map<String, PlayerSkinGradientSet> gradientSets,
            AssetSource source) {
        if (part == null) return null;

        PlayerSkinPart.Variant variant = resolveVariant(part, partId);
        Map<String, PlayerSkinPartTexture> directTextures =
                variant != null && variant.getTextures() != null && !variant.getTextures().isEmpty()
                        ? variant.getTextures()
                        : part.getTextures();
        String greyscalePath =
                variant != null && variant.getGreyscaleTexture() != null
                        ? variant.getGreyscaleTexture()
                        : part.getGreyscaleTexture();
        String colorId = partId != null ? partId.textureId : null;

        if (directTextures != null && !directTextures.isEmpty()) {
            PlayerSkinPartTexture direct =
                    colorId != null ? directTextures.get(colorId) : directTextures.values().iterator().next();
            if (direct != null && direct.getTexture() != null) {
                BufferedImage img = loadImage(direct.getTexture(), source);
                if (img != null) return GradientTinter.copyToArgb(img);
            }
        }

        if (greyscalePath == null) return null;
        BufferedImage base = loadImage(greyscalePath, source);
        if (base == null) return null;

        String gradSetId = part.getGradientSet();
        if (gradSetId == null || gradientSets == null) {
            return GradientTinter.copyToArgb(base);
        }

        PlayerSkinGradientSet gradSet = gradientSets.get(gradSetId);
        if (gradSet == null || gradSet.getGradients() == null || gradSet.getGradients().isEmpty()) {
            return GradientTinter.copyToArgb(base);
        }

        String lookupColor = colorId;
        if (lookupColor == null || !gradSet.getGradients().containsKey(lookupColor)) {
            if ("Skin".equals(gradSetId) && skinTone != null) {
                lookupColor = skinTone;
            } else if ("Hair".equals(gradSetId) && hairColor != null) {
                lookupColor = hairColor;
            }
        }

        PlayerSkinPartTexture gradTex =
                lookupColor != null ? gradSet.getGradients().get(lookupColor) : null;
        if (gradTex == null) {
            gradTex = gradSet.getGradients().values().iterator().next();
        }
        if (gradTex == null || gradTex.getTexture() == null) {
            return GradientTinter.copyToArgb(base);
        }

        BufferedImage lut = loadImage(gradTex.getTexture(), source);
        return lut != null ? GradientTinter.apply(base, lut) : GradientTinter.copyToArgb(base);
    }

    private static PlayerSkinPart.Variant resolveVariant(PlayerSkinPart part, PlayerSkinPartId partId) {
        Map<String, PlayerSkinPart.Variant> variants = part.getVariants();
        if (variants == null || variants.isEmpty()) return null;
        if (partId != null && partId.variantId != null) {
            PlayerSkinPart.Variant v = variants.get(partId.variantId);
            if (v != null) return v;
        }
        if (part.getModel() == null) {
            return variants.values().iterator().next();
        }
        return null;
    }

    private static PlayerSkinPart lookupPart(
            Map<String, PlayerSkinPart> map, PlayerSkinPartId id, boolean allowDefaultFallback) {
        if (map == null || map.isEmpty()) return null;
        if (id != null && id.assetId != null) {
            PlayerSkinPart found = map.get(id.assetId);
            if (found != null) return found;
        }
        if (!allowDefaultFallback) return null;
        for (PlayerSkinPart part : map.values()) {
            if (part.isDefaultAsset()) return part;
        }
        return map.values().iterator().next();
    }

    private static PlayerSkinPartId parsePartId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return PlayerSkinPartId.fromString(raw);
    }

    private static String extractTextureId(String raw) {
        PlayerSkinPartId id = parsePartId(raw);
        return id != null ? id.textureId : null;
    }

    private BlockyModel loadModel(String rawPath, AssetSource source) {
        String normalized = normalizePath(rawPath);
        if (normalized == null) return null;
        return modelCache.computeIfAbsent(
                normalized,
                path -> {
                    byte[] bytes = source.read(path);
                    return bytes == null ? null : BlockyModel.parse(bytes);
                });
    }

    private BufferedImage loadImage(String rawPath, AssetSource source) {
        String normalized = normalizePath(rawPath);
        if (normalized == null) return null;
        return imageCache.computeIfAbsent(
                normalized,
                path -> {
                    byte[] bytes = source.read(path);
                    if (bytes == null) return null;
                    try {
                        return ImageIO.read(new ByteArrayInputStream(bytes));
                    } catch (IOException e) {
                        return null;
                    }
                });
    }

    private static String normalizePath(String path) {
        if (path == null || path.isBlank()) return null;
        String p = path.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        if (p.startsWith("Common/")) p = p.substring("Common/".length());
        return p;
    }

    private static byte[] readCommonAsset(String commonRelativePath) {
        CommonAsset asset = CommonAssetRegistry.getByName(commonRelativePath);
        if (asset == null) return null;
        try {
            return asset.getBlob().join();
        } catch (Exception e) {
            return null;
        }
    }

    private static void update(MessageDigest md, String value) {
        if (value != null) {
            md.update(value.getBytes(StandardCharsets.UTF_8));
        }
        md.update((byte) 0);
    }
}
