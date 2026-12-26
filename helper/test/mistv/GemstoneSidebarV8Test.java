package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class GemstoneSidebarV8Test {
    public static void main(String[] args) {
        List<String> nativeRows = new ArrayList<>(Arrays.asList("adm:tv", "adm:videos"));
        List<String> rows = GemstoneSidebarV8.rootRows(nativeRows);
        if (!rows.equals(Arrays.asList("mi-dashboard", "adm:tv", "adm:videos"))
                || !nativeRows.equals(Arrays.asList("adm:tv", "adm:videos")))
            throw new AssertionError("Dashboard must not mutate native ADM rows");
        if (GemstoneSidebarV8.group(null, rows.get(0))
                || GemstoneSidebarV8.nativeGroup(null, rows.get(0)))
            throw new AssertionError("Dashboard must dispatch as a separate destination");
        if (rows.contains("mi-sidebar-settings"))
            throw new AssertionError("Settings belong in the shared footer, not the native menu list");
        List<String> sections = new ArrayList<>(Arrays.asList("shortcuts", "recent", "videos", "phoenix:movies"));
        if (!DashboardV62.visibleRows(sections, null, true).equals(
                Arrays.asList("recent", "videos", "phoenix:movies")))
            throw new AssertionError("Standalone dashboard must retain media shelves without stock menu discovery");
        if (!DashboardV62.visibleRows(new ArrayList<>(sections), null, false).equals(Collections.emptyList()))
            throw new AssertionError("Ordinary stock behavior must remain unchanged");
        System.out.println("PASS: separate dashboard destination, unchanged ADM rows and opt-in standalone shelves");
    }
}
