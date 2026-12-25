package mistv;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import sage.PseudoMenu;
import sage.ZPseudoComp;

public final class SidebarArtworkV55 {
    private static final String TAG = "modern-sidebar-v55";
    private static final int LIMIT = 8;
    private static final long BYTE_LIMIT = 32L * 1024 * 1024;
    private static final Cache CACHE = new Cache(new File(System.getProperty("java.io.tmpdir"), TAG));

    private SidebarArtworkV55() {}

    public static Object image(Object source, Object component) {
        if (!(source instanceof String) && !(source instanceof File)) return source;
        File file = source instanceof File ? (File) source : new File((String) source);
        if (!file.isAbsolute() || !file.getName().toLowerCase(Locale.ROOT).endsWith(".png")) return source;
        if (!(component instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar artwork requires a live UI component");
        WeakReference<ZPseudoComp> reference = new WeakReference<>((ZPseudoComp) component);
        File result = CACHE.image(file, component, () -> {
            ZPseudoComp current = reference.get();
            if (current == null || !Objects.equals(source,
                    current.getRelatedContext().safeLookup("gBGMainMenuSubmenuImage"))) return;
            PseudoMenu menu = current.getUIMgr().getCurrUI();
            if (menu != null) menu.refreshByValue("MiSidebar", true);
        });
        return result == null || result.equals(file) ? source : result;
    }

    static BufferedImage trim(BufferedImage image) {
        if (!image.getColorModel().hasAlpha()) return image;
        int top = 0, bottom = image.getHeight();
        while (top < bottom && transparentRow(image, top)) top++;
        if (top == bottom) return image;
        while (bottom > top && transparentRow(image, bottom - 1)) bottom--;
        return top == 0 && bottom == image.getHeight() ? image
                : image.getSubimage(0, top, image.getWidth(), bottom - top);
    }

    private static boolean transparentRow(BufferedImage image, int y) {
        for (int x = 0; x < image.getWidth(); x++)
            if ((image.getRGB(x, y) >>> 24) != 0) return false;
        return true;
    }

    static File prepare(File source, File directory) throws IOException {
        String identity = source.getCanonicalPath() + ":" + source.lastModified() + ":" + source.length();
        File cached = new File(directory, UUID.nameUUIDFromBytes(
                identity.getBytes(StandardCharsets.UTF_8)) + ".png");
        if (cached.isFile()) {
            Files.setLastModifiedTime(cached.toPath(),
                    java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            return cached;
        }
        BufferedImage original = ImageIO.read(source);
        if (original == null) throw new IOException("Unsupported sidebar image: " + source);
        BufferedImage cropped = trim(original);
        if (cropped == original) return source;
        Files.createDirectories(directory.toPath());
        File temporary = Files.createTempFile(directory.toPath(), "sidebar-", ".tmp").toFile();
        try {
            if (!ImageIO.write(cropped, "png", temporary))
                throw new IOException("Cannot encode cropped sidebar image");
            try {
                Files.move(temporary.toPath(), cached.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary.toPath(), cached.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
        retain(directory);
        if (!cached.isFile()) throw new IOException("Cropped sidebar exceeds cache budget: " + source);
        return cached;
    }

    static void retain(File directory) throws IOException {
        if (!TAG.equals(directory.getName())) throw new IOException("Unexpected sidebar cache: " + directory);
        File[] files = directory.listFiles(file -> file.isFile()
                && file.getName().matches("[0-9a-f-]{36}\\.png"));
        if (files == null) throw new IOException("Cannot list sidebar cache: " + directory);
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        long bytes = 0;
        for (File file : files) bytes += file.length();
        for (int i = 0; i < files.length && (files.length - i > LIMIT || bytes > BYTE_LIMIT); i++) {
            long length = files[i].length();
            Files.delete(files[i].toPath());
            bytes -= length;
        }
    }

    private static final class Entry {
        final Map<Object, Runnable> listeners = new WeakHashMap<>();
        File result;
        boolean pending;
        long expires;
    }

    static final class Cache {
        private final Map<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
        private final File directory;
        private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(LIMIT), action -> {
                    Thread thread = new Thread(action, "ModernSidebarArtworkV55");
                    thread.setDaemon(true);
                    return thread;
                });

        Cache(File directory) {
            this.directory = directory;
            worker.allowCoreThreadTimeOut(true);
        }

        synchronized File image(File source, Object owner, Runnable ready) {
            String key = source.getAbsolutePath() + ":" + source.lastModified() + ":" + source.length();
            Entry entry = entries.get(key);
            if (entry == null) {
                entry = new Entry();
                entries.put(key, entry);
                if (entries.size() > LIMIT) entries.remove(entries.keySet().iterator().next());
            }
            if (entry.result != null && !entry.result.isFile()) entry.result = null;
            if (!entry.pending && (System.currentTimeMillis() >= entry.expires || entry.result == null)) {
                entry.pending = true;
                Entry request = entry;
                try {
                    worker.execute(() -> load(source, request));
                } catch (RejectedExecutionException full) {
                    entry.pending = false;
                    entry.result = source;
                    entry.expires = System.currentTimeMillis() + 15000;
                    System.out.println("Modern STV: sidebar artwork queue full; using native image: " + source);
                }
            }
            if (entry.pending) entry.listeners.put(owner, ready);
            return entry.result;
        }

        private void load(File source, Entry entry) {
            File result;
            long ttl = 60000;
            try {
                result = prepare(source, directory);
            } catch (IOException error) {
                result = source;
                ttl = 15000;
                System.out.println("Modern STV: sidebar trim unavailable; using native image: "
                        + source + ": " + error);
            }
            List<Runnable> listeners;
            synchronized (this) {
                entry.result = result;
                entry.expires = System.currentTimeMillis() + ttl;
                entry.pending = false;
                listeners = new ArrayList<>(entry.listeners.values());
                entry.listeners.clear();
            }
            for (Runnable listener : listeners) {
                try {
                    listener.run();
                } catch (RuntimeException error) {
                    System.out.println("Modern STV: unable to refresh sidebar artwork: " + error);
                }
            }
        }

        void close() {
            worker.shutdownNow();
        }
    }
}
