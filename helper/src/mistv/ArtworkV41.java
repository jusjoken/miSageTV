package mistv;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import sage.Catbert;
import sage.PseudoMenu;
import sage.ZPseudoComp;

public final class ArtworkV41 {
    private static final String TAG = "modern-stv-v41";
    private static final int LIMIT = 256;
    private static final Cache CACHE = new Cache(ArtworkV41::prepare);

    private ArtworkV41() {}

    public static Object image(Object source, boolean poster, Object component) {
        if (!(source instanceof String) && !(source instanceof File)) return source;
        File file = source instanceof File ? (File) source : new File((String) source);
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (!file.isAbsolute() || !(name.endsWith(".jpg") || name.endsWith(".jpeg"))) return source;
        if (!(component instanceof ZPseudoComp))
            throw new IllegalArgumentException("Cached artwork requires a live UI component");
        ZPseudoComp ui = (ZPseudoComp) component;
        Object key = ui.getRelatedContext().safeLookup("MiDashboardCardKey");
        WeakReference<ZPseudoComp> reference = new WeakReference<>(ui);
        return CACHE.image(file, poster, ui, () -> {
            ZPseudoComp current = reference.get();
            if (current == null || !java.util.Objects.equals(key,
                    current.getRelatedContext().safeLookup("MiDashboardCardKey"))) return;
            PseudoMenu menu = current.getUIMgr().getCurrUI();
            if (menu != null) menu.refreshByValue("MiDashboardCardKey", key);
        });
    }

    interface Transform {
        File create(File source, boolean poster) throws Exception;
    }

    static final class Entry {
        final Map<Object, Runnable> listeners = new WeakHashMap<>();
        Object result;
        boolean pending;
        long expires;
    }

    static final class Cache {
        private final Map<String, Entry> entries = new LinkedHashMap<>(32, 0.75f, true);
        private final Transform transform;
        private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(64), action -> {
                    Thread thread = new Thread(action, "ModernArtworkV41");
                    thread.setDaemon(true);
                    return thread;
                });

        Cache(Transform transform) {
            this.transform = transform;
            worker.allowCoreThreadTimeOut(true);
        }

        synchronized Object image(File source, boolean poster, Object owner, Runnable ready) {
            String key = source.getAbsolutePath() + (poster ? ":poster" : ":landscape");
            Entry entry = entries.get(key);
            if (entry == null) {
                entry = new Entry();
                entries.put(key, entry);
                if (entries.size() > LIMIT) entries.remove(entries.keySet().iterator().next());
            }
            if (!entry.pending && System.currentTimeMillis() >= entry.expires) {
                entry.pending = true;
                Entry request = entry;
                try {
                    worker.execute(() -> load(source, poster, request));
                } catch (RejectedExecutionException full) {
                    entry.pending = false;
                    entry.result = source;
                    entry.expires = System.currentTimeMillis() + 15000;
                    System.out.println("Modern STV: artwork queue full; using native image: " + source);
                }
            }
            if (entry.pending) entry.listeners.put(owner, ready);
            return entry.result;
        }

        private void load(File source, boolean poster, Entry entry) {
            Object result;
            long ttl = 60000;
            try {
                result = transform.create(source, poster);
                if (result == null) throw new IOException("Image transform returned no file");
            } catch (Exception error) {
                result = source;
                ttl = 15000;
                System.out.println("Modern STV: reduced artwork unavailable; using native image: "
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
                    System.out.println("Modern STV: unable to refresh cached artwork: " + error);
                }
            }
        }

        synchronized void forget(File file) {
            entries.values().removeIf(entry -> file.equals(entry.result));
        }

        void close() {
            worker.shutdownNow();
        }
    }

    static int[] dimensions(File source, boolean poster) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(source)) {
            if (input == null) throw new IOException("Cannot open image: " + source);
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported image: " + source);
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                double scale = Math.min(1.0, Math.min((poster ? 256.0 : 512.0) / width,
                        (poster ? 384.0 : 288.0) / height));
                return new int[] { Math.max(1, (int) Math.round(width * scale)),
                        Math.max(1, (int) Math.round(height * scale)) };
            } finally {
                reader.dispose();
            }
        }
    }

    static String identity(File source, int width, int height) throws IOException {
        return source.getCanonicalPath() + ":" + source.lastModified() + ":" + source.length()
                + ":" + width + "x" + height;
    }

    private static File prepare(File source, boolean poster) throws Exception {
        int[] size = dimensions(source, poster);
        Catbert.Context context = new Catbert.Context();
        context.setLocal("MiArtSource", source);
        context.setLocal("MiArtId", identity(source, size[0], size[1]));
        String expression = "phoenix_image_CreateImageAsFile(MiArtId,\"" + TAG
                + "\",MiArtSource,\"{name: scale, width: " + size[0] + ", height: " + size[1]
                + "}\",false)";
        Object result = Catbert.evaluateExpression(expression, context, null, null);
        if (!(result instanceof File) || !((File) result).isFile() || ((File) result).length() == 0)
            throw new IOException("Phoenix returned no cached image: " + result);
        File cached = (File) result;
        Files.setLastModifiedTime(cached.toPath(), FileTime.fromMillis(System.currentTimeMillis()));
        trim(cached.getParentFile());
        return cached;
    }

    static void trim(File directory) throws IOException {
        if (!TAG.equals(directory.getName())) throw new IOException("Unexpected artwork cache: " + directory);
        File[] files = directory.listFiles(file -> file.isFile()
                && file.getName().matches("[0-9a-f]{32}\\.jpg"));
        if (files == null) throw new IOException("Cannot list artwork cache: " + directory);
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        long bytes = 0;
        for (File file : files) bytes += file.length();
        for (int i = 0; i < files.length && (files.length - i > LIMIT || bytes > 64L * 1024 * 1024); i++) {
            long length = files[i].length();
            Files.delete(files[i].toPath());
            bytes -= length;
            CACHE.forget(files[i]);
        }
    }
}
