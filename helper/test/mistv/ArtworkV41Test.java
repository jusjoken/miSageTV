package mistv;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;

public final class ArtworkV41Test {
    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("modern-artwork-test-").toFile();
        List<File> files = new ArrayList<>();
        try {
            File source = new File(directory, "poster.jpg");
            files.add(source);
            ImageIO.write(new BufferedImage(680, 1000, BufferedImage.TYPE_INT_RGB), "jpg", source);
            int[] size = ArtworkV41.dimensions(source, true);
            check(size[0] == 256 && size[1] == 376, "Poster must fit 256x384 without stretching");
            size = ArtworkV41.dimensions(source, false);
            check(size[0] == 196 && size[1] == 288, "Landscape fallback must preserve aspect");
            File small = new File(directory, "small.jpg");
            files.add(small);
            ImageIO.write(new BufferedImage(120, 180, BufferedImage.TYPE_INT_RGB), "jpg", small);
            size = ArtworkV41.dimensions(small, true);
            check(size[0] == 120 && size[1] == 180, "Do not upscale small sources");
            String first = ArtworkV41.identity(source, 256, 376);
            check(source.setLastModified(source.lastModified() + 5000), "Update test timestamp");
            check(!first.equals(ArtworkV41.identity(source, 256, 376)), "Changed artwork needs a new disk key");

            File diskCache = new File(directory, "modern-stv-v41");
            Files.createDirectory(diskCache.toPath());
            for (int i = 0; i < 257; i++) {
                File cached = new File(diskCache, String.format("%032x.jpg", i));
                files.add(cached);
                Files.write(cached.toPath(), new byte[] {1});
                Files.setLastModifiedTime(cached.toPath(), FileTime.fromMillis(1000 + i));
            }
            File oversized = new File(diskCache, "ffffffffffffffffffffffffffffffff.jpg");
            files.add(oversized);
            try (RandomAccessFile sparse = new RandomAccessFile(oversized, "rw")) {
                sparse.setLength(64L * 1024 * 1024 + 1);
            }
            Files.setLastModifiedTime(oversized.toPath(), FileTime.fromMillis(100));
            ArtworkV41.trim(diskCache);
            check(diskCache.list().length == 256 && !oversized.exists(),
                    "Disk retention must enforce both 256 files and 64 MiB");
            check(source.isFile(), "Never trim original artwork outside the private cache");
            files.add(diskCache);

            AtomicInteger calls = new AtomicInteger();
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch ready = new CountDownLatch(1);
            File result = new File(directory, "cached.jpg");
            ArtworkV41.Cache cache = new ArtworkV41.Cache((file, poster) -> {
                check(!Thread.currentThread().getName().equals("main"), "Never transform on the caller thread");
                calls.incrementAndGet();
                started.countDown();
                check(release.await(5, TimeUnit.SECONDS), "Release worker");
                return result;
            });
            try {
                Object owner = new Object();
                check(cache.image(source, true, owner, ready::countDown) == null, "Pending image uses underlay");
                check(started.await(5, TimeUnit.SECONDS), "Worker starts");
                check(cache.image(source, true, owner, ready::countDown) == null, "Duplicate stays pending");
                release.countDown();
                check(ready.await(5, TimeUnit.SECONDS), "Completion notifies UI");
                check(result.equals(cache.image(source, true, owner, ready::countDown)), "Reuse cached file");
                check(calls.get() == 1, "Duplicate requests must coalesce");
            } finally {
                release.countDown();
                cache.close();
            }
            CountDownLatch failed = new CountDownLatch(1);
            ArtworkV41.Cache failure = new ArtworkV41.Cache((file, poster) -> {
                throw new java.io.IOException("expected test transform failure");
            });
            try {
                Object owner = new Object();
                failure.image(source, true, owner, failed::countDown);
                check(failed.await(5, TimeUnit.SECONDS), "Failure must notify UI too");
                check(source.equals(failure.image(source, true, owner, () -> {})),
                        "A logged transform failure preserves native original-art loading");
            } finally {
                failure.close();
            }
            check("https://example.invalid/art.jpg".equals(
                    ArtworkV41.image("https://example.invalid/art.jpg", true, null)),
                    "Remote resources must stay on the native path");
            check("modern-v8-icons/images.png".equals(
                    ArtworkV41.image("modern-v8-icons/images.png", false, null)),
                    "Keep relative/tinted/transparent UI assets unchanged");
            System.out.println("PASS: artwork fit, invalidation, disk bounds, asynchronous coalescing, completion and failure fallback");
        } finally {
            for (File file : files) Files.deleteIfExists(file.toPath());
            Files.delete(directory.toPath());
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
