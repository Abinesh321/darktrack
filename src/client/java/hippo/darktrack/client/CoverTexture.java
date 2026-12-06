package hippo.darktrack.client;

import com.mojang.blaze3d.platform.NativeImage;
import hippo.darktrack.MediaSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class CoverTexture {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("darktrack", "cover");

    private static DynamicTexture texture = null;
    private static int loadedVersion = -1;
    private static int width = 0;
    private static int height = 0;

    // Returns the cover's texture id, or null if there's no cover yet. Call on the render thread.
    public static Identifier get() {
        int version = MediaSession.getCoverVersion();
        if (version != loadedVersion) {
            loadedVersion = version;
            load();
        }
        return texture != null ? ID : null;
    }

    public static int getWidth() { return width; }
    public static int getHeight() { return height; }

    private static void load() {
        try {
            Path file = MediaSession.getCoverFile();
            if (file == null || Files.size(file) == 0) return;   // nothing yet: keep what we have

            try (InputStream in = Files.newInputStream(file)) {
                NativeImage image = NativeImage.read(in);
                width = image.getWidth();
                height = image.getHeight();

                Minecraft mc = Minecraft.getInstance();
                if (texture != null) {
                    mc.getTextureManager().release(ID);   // remove the previous cover
                }
                texture = new DynamicTexture(() -> "darktrack cover", image);
                mc.getTextureManager().register(ID, texture);
            }
        } catch (Exception e) {
            System.out.println("[Darktrack] Could not load cover: " + e);
        }
    }
}