package mistv;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

public final class SidebarArtworkV55Test {
    public static void main(String[] args) throws Exception {
        BufferedImage padded = new BufferedImage(8, 12, BufferedImage.TYPE_INT_ARGB);
        for (int y = 3; y < 10; y++)
            for (int x = 0; x < 7; x++) padded.setRGB(x, y, 0x80445566);
        padded.setRGB(0, 3, 0x01445566);
        BufferedImage cropped = SidebarArtworkV55.trim(padded);
        check(cropped.getWidth() == 8 && cropped.getHeight() == 7, "Remove only vertical transparent margins");
        for (int y = 0; y < 7; y++)
            for (int x = 0; x < 8; x++)
                check(cropped.getRGB(x, y) == padded.getRGB(x, y + 3), "Preserve every color/alpha pixel and horizontal padding");
        BufferedImage solid = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        check(SidebarArtworkV55.trim(solid) == solid, "Opaque artwork stays native");
        check(SidebarArtworkV55.trim(cropped) == cropped, "Partly transparent visible edge rows must remain");
        BufferedImage empty = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        check(SidebarArtworkV55.trim(empty) == empty, "An intentionally transparent image stays transparent");

        File root = Files.createTempDirectory("sidebar-artwork-test-").toFile();
        File directory = new File(root, "modern-sidebar-v55");
        List<File> originals = new ArrayList<>();
        SidebarArtworkV55.Cache cache = new SidebarArtworkV55.Cache(directory);
        try {
            File source = new File(root, "padded.png");
            originals.add(source);
            ImageIO.write(padded, "png", source);
            byte[] originalBytes = Files.readAllBytes(source.toPath());
            Object owner = new Object();
            CountDownLatch ready = new CountDownLatch(1);
            check(cache.image(source, owner, ready::countDown) == null, "First request remains asynchronous");
            check(ready.await(5, TimeUnit.SECONDS), "Background crop notifies owner");
            File result = cache.image(source, owner, () -> { throw new AssertionError("A cache hit must not notify again"); });
            check(result != null && !result.equals(source), "Use the cropped cached PNG");
            BufferedImage encoded = ImageIO.read(result);
            check(encoded.getHeight() == 7, "Cached image has no blank vertical bands");
            check(java.util.Arrays.equals(cropped.getRGB(0, 0, 8, 7, null, 0, 8),
                    encoded.getRGB(0, 0, 8, 7, null, 0, 8)), "PNG cache preserves exact color and partial alpha");
            check(java.util.Arrays.equals(originalBytes, Files.readAllBytes(source.toPath())), "Never alter theme artwork");
            check(cache.image(source, owner, () -> {}) == result, "Repeated requests reuse the cache");
            Files.delete(result.toPath());
            CountDownLatch recreated = new CountDownLatch(1);
            check(cache.image(source, owner, recreated::countDown) == null,
                    "A removed cache file must use the native source while regenerating");
            check(recreated.await(5, TimeUnit.SECONDS) && result.isFile(), "Evicted disk artwork is regenerated");
            Files.setLastModifiedTime(source.toPath(), FileTime.fromMillis(source.lastModified() + 5000));
            File changed = SidebarArtworkV55.prepare(source, directory);
            check(!changed.equals(result), "Changed source identity gets a new cropped image");

            File nativeSource = new File(root, "solid.png");
            originals.add(nativeSource);
            ImageIO.write(solid, "png", nativeSource);
            check(SidebarArtworkV55.prepare(nativeSource, directory).equals(nativeSource), "Standard-like artwork stays native");
            File invalid = new File(root, "invalid.png");
            originals.add(invalid);
            Files.write(invalid.toPath(), new byte[] {1, 2, 3});
            CountDownLatch failed = new CountDownLatch(1);
            cache.image(invalid, owner, failed::countDown);
            check(failed.await(5, TimeUnit.SECONDS)
                    && invalid.equals(cache.image(invalid, owner, () -> {})),
                    "A logged read failure must complete and preserve native loading");
            for (int i = 0; i < 9; i++) {
                File extra = new File(directory, UUID.randomUUID() + ".png");
                Files.write(extra.toPath(), new byte[] {1});
                Files.setLastModifiedTime(extra.toPath(), FileTime.fromMillis(i + 1));
            }
            File oversized = new File(directory, UUID.randomUUID() + ".png");
            try (RandomAccessFile output = new RandomAccessFile(oversized, "rw")) {
                output.setLength(32L * 1024 * 1024 + 1);
            }
            Files.setLastModifiedTime(oversized.toPath(), FileTime.fromMillis(0));
            SidebarArtworkV55.retain(directory);
            check(directory.list().length <= 8 && !oversized.exists(), "Disk cache enforces count and byte limits");
            check(source.isFile() && nativeSource.isFile(), "Retention never touches originals");
            System.out.println("PASS: exact vertical trim, partial alpha, native/transparent preservation, async cache, disk eviction/invalidation and bounded retention");
            if (args.length > 0) {
                BufferedImage real = ImageIO.read(new File(args[0]));
                BufferedImage trimmed = SidebarArtworkV55.trim(real);
                check(real.getWidth() == 700 && real.getHeight() == 1920
                        && trimmed.getWidth() == 700 && trimmed.getHeight() == 1707,
                        "Actual MBDiamond padding must be removed without horizontal changes");
                check(java.util.Arrays.equals(real.getRGB(0, 107, 700, 1707, null, 0, 700),
                        trimmed.getRGB(0, 0, 700, 1707, null, 0, 700)), "All actual MBDiamond pixels remain exact");
                System.out.println("PASS: installed MBDiamond 700x1920 -> 700x1707, exact pixel-preserving vertical trim");
            }
        } finally {
            cache.close();
            for (File file : originals) Files.deleteIfExists(file.toPath());
            File[] generated = directory.listFiles();
            if (generated != null) for (File file : generated) Files.deleteIfExists(file.toPath());
            Files.deleteIfExists(directory.toPath());
            Files.delete(root.toPath());
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
