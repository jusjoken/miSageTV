package mistv;

public final class PluginImportGuardTest {
    public static void main(String[] args) {
        checkWarning(false, "SageTV 9", "Gemstone");
        checkWarning(true, "Gemstone", "SageTV 9");
        System.out.println("PASS: mismatched targets warn only when the matching plugin is not enabled");
    }

    private static void checkWarning(boolean gemstone, String actual, String wrong) {
        String warning = PluginImportGuard.wrongTargetWarning("test-ui", gemstone, false);
        if (warning == null || !warning.contains("test-ui") ||
            !warning.contains("The " + wrong + " plugin") ||
            !warning.contains("using " + actual) ||
            !warning.contains("miSageTV for " + actual))
            throw new AssertionError("Unexpected warning: " + warning);
        if (PluginImportGuard.wrongTargetWarning("test-ui", gemstone, true) != null)
            throw new AssertionError("A matching enabled plugin should suppress the warning");
    }
}
