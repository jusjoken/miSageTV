from pathlib import Path
import sys


core = Path(sys.argv[1])
target = Path(sys.argv[2])
if target.exists():
    raise SystemExit("Refusing to overwrite generated Studio tool: " + str(target))
source = (core / "java/sage/StudioFrame.java").read_text()
start = source.index("        // Now do the magic of creating the STVI file automatically.")
end = source.index("        try\n        {\n          patchGroup.defaultModule.saveXML", start)
body = source[start:end]
list_start = body.index("        javax.swing.ListModel lm = diffList.getModel();")
list_end = body.index("        // Create the STVImported hook", list_start)
body = body[:list_start] + body[list_end:]
body = body.replace("WidgetOp op = (WidgetOp) diffOps.get(i);",
                    "DiffOp op = new DiffOp(diffOps.get(i));")
helpers = source[source.index("  private String addEscapes("):
                 source.index("  private void addParentActionChainToTrans(")]
helpers = helpers.replace("private String", "private static String").replace(
    "private Widget", "private static Widget")
constants = source[source.index("  private static final int CONTAIN_OP ="):
                   source.index("  public static class WidgetOp")]
header = source[:source.index("package sage;")]
java = header + """package sage;

/** Uses Studio's unchanged STVI generation block without its save dialog. */
public final class MiStageTVSTViTool {
  public static void main(String[] args) throws Throwable {
    if (args.length != 3) throw new IllegalArgumentException("Expected stock, updated and output XML paths");
    TestUtils.initializeSageTVForTesting();
    java.io.File stock = new java.io.File(args[0]);
    java.lang.reflect.Field widgetFile = Wizard.class.getDeclaredField("widgetDBFile");
    widgetFile.setAccessible(true);
    widgetFile.set(Wizard.getInstance(), stock);
    export(stock, new java.io.File(args[1]), new java.io.File(args[2]));
  }

  private static Object member(Object operation, String name) throws Exception {
    java.lang.reflect.Field field = StudioFrame.WidgetOp.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(operation);
  }

  // Studio's operation fields are package-private across the extension classloader.
  private static final class DiffOp {
    final int opType;
    final Widget w1, w2;
    final byte pn;
    final String pv;
    DiffOp(Object operation) throws Exception {
      opType = ((Number) member(operation, "opType")).intValue();
      w1 = Widget.class.cast(member(operation, "w1"));
      w2 = Widget.class.cast(member(operation, "w2"));
      pn = ((Number) member(operation, "pn")).byteValue();
      pv = String.class.cast(member(operation, "pv"));
    }
  }

  public static java.io.File export(java.io.File stock, java.io.File modern,
      java.io.File output) throws Exception {
    if (output.exists()) throw new java.io.IOException("Output already exists: " + output);
    java.util.Properties prefs = new java.util.Properties();
    prefs.put("STV", stock.toString());
    tv.sage.ModuleGroup original = tv.sage.ModuleManager.loadModuleGroup(prefs);
    prefs.put("STV", modern.toString());
    tv.sage.ModuleGroup updated = tv.sage.ModuleManager.loadModuleGroup(prefs);
    try {
      Widget[] oldWidgets = original.getWidgets();
      Widget[] newWidgets = updated.getWidgets();
      java.util.Vector diffOps = new StudioFrame().generateDiffOpsUID(
          newWidgets, newWidgets.length, oldWidgets, oldWidgets.length);
""" + body + """
      try {
        patchGroup.defaultModule.saveXML(output, null);
      } finally {
        patchGroup.dispose();
      }
      System.out.println("miStageTV Studio STVI exported: " + diffOps.size() + " UID operations");
      return output;
    } finally {
      original.dispose();
      updated.dispose();
    }
  }
""" + helpers + constants + "}\n"
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text(java)
print("Generated Java 8-compatible exporter from Studio's native UID diff/generation code")
