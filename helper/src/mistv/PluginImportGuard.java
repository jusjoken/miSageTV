package mistv;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import sage.SageTV;
import sage.UIManager;
import sage.Widget;
import sage.plugin.CorePluginManager;
import tv.sage.ModuleGroup;
import tv.sage.SageException;

public final class PluginImportGuard {
    private PluginImportGuard() {}

    public static boolean apply(String uiName, String target) throws SageException, InvocationTargetException {
        UIManager ui = UIManager.getLocalUIByName(uiName);
        if (ui == null) throw new IllegalStateException("miSageTV import has no UI context: " + uiName);
        if (!"stock".equals(target) && !"gemstone".equals(target))
            throw new IllegalArgumentException("Unknown miSageTV target: " + target);

        ModuleGroup group = ui.getModuleGroup();
        boolean gemstone = group.symbolMap.containsKey("JUSJOKEN-826266");
        if (gemstone != "gemstone".equals(target)) {
            System.out.println("miSageTV: skipping " + target + " import for a different STV");
            String matchingPlugin = gemstone ? "misagetv-gemstone" : "misagetv-stock";
            boolean matchingEnabled = CorePluginManager.getInstance().isPluginEnabled(matchingPlugin, ui);
            String warning = wrongTargetWarning(uiName, gemstone, matchingEnabled);
            if (warning != null)
                SageTV.api("PostSystemMessage", new Object[] {1204, 2, warning, null});
            return false;
        }
        String dashboard = gemstone ? "MIGEMDASH-1" : "MISTV3-1";
        if (group.symbolMap.containsKey(dashboard)) {
            System.out.println("miSageTV: skipping " + target + " import; dashboard is already present");
            return false;
        }
        Widget version = group.symbolMap.get("OPUS4A-179706");
        if (version == null || !"\"9.2.9.3\"".equals(version.getProperty(Widget.VALUE)))
            throw new IllegalStateException("miSageTV requires the SageTV 9.2.9.3 STV");
        if (gemstone) {
            Widget gemVersion = group.symbolMap.get("JUSJOKEN-8854113");
            if (gemVersion == null || !"GemstoneSTViVersion = \"1.0701\"".equals(gemVersion.getName()))
                throw new IllegalStateException("miSageTV requires Gemstone 1.0701");
        }
        File parent = new File(group.defaultModule.description()).getAbsoluteFile().getParentFile();
        File patch = new File(parent, "miSageTV-" + target + ".patch.xml");
        if (!patch.isFile()) throw new IllegalStateException("miSageTV import is missing: " + patch);
        group.importXML(patch, ui);
        return true;
    }

    static String wrongTargetWarning(String uiName, boolean gemstone, boolean matchingEnabled) {
        if (matchingEnabled) return null;
        String actual = gemstone ? "Gemstone" : "SageTV 9";
        String wrong = gemstone ? "SageTV 9" : "Gemstone";
        return "miSageTV: The " + wrong + " plugin is enabled for UI " + uiName +
            ", which is using " + actual + ". Install and enable miSageTV for " + actual +
            " for this UI. The incompatible import was skipped.";
    }
}
