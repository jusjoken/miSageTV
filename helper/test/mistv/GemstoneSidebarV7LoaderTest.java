package mistv;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Paths;

public final class GemstoneSidebarV7LoaderTest {
    public static void main(String[] args) throws Exception {
        Class.forName("mistv.GemstoneSidebarV2$Source");
        Class.forName("mistv.GemstoneSidebarV5");
        try (URLClassLoader loader = new URLClassLoader(
                new URL[] {Paths.get(args[0]).toUri().toURL()}, GemstoneSidebarV7LoaderTest.class.getClassLoader()) {
            @Override
            protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("mistv.GemstoneSidebarV7")) return super.loadClass(name, resolve);
                Class<?> result = findLoadedClass(name);
                if (result == null) result = findClass(name);
                if (resolve) resolveClass(result);
                return result;
            }
        }) {
            Class<?> source = Class.forName("mistv.GemstoneSidebarV7$Source", true, loader);
            source.getDeclaredMethods();
            Class<?> model = Class.forName("mistv.GemstoneSidebarV7Core$Model", true, loader);
            Class<?> facade = Class.forName("mistv.GemstoneSidebarV7", true, loader);
            facade.getDeclaredMethods();
            if (source.getInterfaces()[0].getClassLoader() != loader
                    || model.getClassLoader() != loader || facade.getClassLoader() != loader)
                throw new AssertionError("Hot-loaded helper must own all package-private model types");
        }
        System.out.println("PASS: new helper loader works with old V2/V5 already loaded by its parent");
    }
}
