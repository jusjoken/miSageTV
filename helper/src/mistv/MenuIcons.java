package mistv;

/** Match retained stock widget identities, not localized or user-configured labels. */
public final class MenuIcons {
    private MenuIcons() {}

    public static String image(String key) {
        if (key == null) return "circle-dot";
        switch (key) {
            case "Home": return "house";
            case "Appearance": return "palette";
            case "Dark": return "moon";
            case "Light": return "sun";
            case "SageTV": return "monitor";
            case "Classic Home": return "layout-dashboard";
            case "Standard STV": return "undo-2";
            case "Refresh Menus": return "refresh-cw";
            default: break;
        }
        int separator = key.lastIndexOf('/');
        if (separator < 0) return "circle-dot";
        switch (key.substring(separator + 1)) {
            case "OPUS4A-125532": return "tv";
            case "OPUS4A-125533":
            case "OPUS4A-125756":
            case "OPUS4A-177227":
            case "OPUS4A-174205": return "clapperboard";
            case "OPUS4A-125543":
            case "OPUS4A-125774":
            case "OPUS4A-174481": return "eighth-notes";
            case "OPUS4A-125544":
            case "OPUS4A-125791": return "images";
            case "OPUS4A-125545":
            case "OPUS4A-125745":
            case "OPUS4A-125759":
            case "OPUS4A-125777":
            case "OPUS4A-125794":
            case "OPUS4A-125807":
            case "OPUS4A-125810":
            case "OPUS4A-125813":
            case "OPUS4A-125816":
            case "OPUS4A-125819":
            case "OPUS4A-174339":
            case "OPUS4A-174343":
            case "OPUS4A-174401":
            case "OPUS4A-174413":
            case "OPUS4A-174465":
            case "OPUS4A-174469":
            case "OPUS4A-174570":
            case "OPUS4A-174562":
            case "OPUS4A-174566": return "search";
            case "OPUS4A-210801":
            case "OPUS4A-174440":
            case "OPUS4A-174505":
            case "OPUS4A-174552": return "folder";
            case "OPUS4A-125546":
            case "OPUS4A-174686": return "globe";
            case "OPUS4A-125547":
            case "OPUS4A-125851": return "settings";
            case "OPUS4A-125548":
            case "OPUS4A-125873": return "log-out";
            case "OPUS4A-210723": return "server";
            case "OPUS4A-125733":
            case "OPUS4A-174066":
            case "OPUS4A-174097":
            case "OPUS4A-177219":
            case "OPUS4A-193522":
            case "OPUS4A-193527":
            case "OPUS4A-193528":
            case "OPUS4A-193529":
            case "OPUS4A-175441":
            case "OPUS4A-174100":
            case "OPUS4A-174158":
            case "OPUS4A-174170": return "list-video";
            case "OPUS4A-177223": return "archive";
            case "OPUS4A-125739":
            case "OPUS4A-211882": return "radio";
            case "OPUS4A-125736":
            case "OPUS4A-174497":
            case "OPUS4A-174202":
            case "OPUS4A-174203":
            case "OPUS4A-174204":
            case "OPUS4A-174267":
            case "OPUS4A-174272":
            case "OPUS4A-174277": return "calendar-days";
            case "OPUS4A-174228":
            case "OPUS4A-125742":
            case "OPUS4A-174242":
            case "OPUS4A-177251":
            case "OPUS4A-177250":
            case "OPUS4A-174248":
            case "OPUS4A-174201":
            case "OPUS4A-174261": return "calendar-clock";
            case "OPUS4A-174071": return "layout-dashboard";
            case "OPUS4A-125840": return "newspaper";
            case "OPUS4A-174428": return "list";
            case "OPUS4A-174432":
            case "OPUS4A-125762":
            case "OPUS4A-174485": return "disc-3";
            case "OPUS4A-188091":
            case "OPUS4A-174493":
            case "OPUS4A-126034": return "tags";
            case "OPUS4A-174436":
            case "OPUS4A-174501": return "list-music";
            case "OPUS4A-125768":
            case "OPUS4A-125866": return "refresh-cw";
            case "OPUS4A-174489":
            case "OPUS4A-174337":
            case "OPUS4A-174405":
            case "OPUS4A-174473": return "users";
            case "OPUS4A-125801": return "play";
            case "OPUS4A-192109": return "shuffle";
            case "OPUS4A-125825": return "cloud-sun";
            case "OPUS4A-174663":
            case "OPUS4A-199209": return "tv";
            case "OPUS4A-174715":
            case "NFLX1-1597045": return "monitor";
            case "OPUS4A-174719":
            case "NFLX1-1597048": return "download";
            case "OPUS4A-174690": return "gamepad-2";
            case "NFLX1-1597044": return "network";
            case "NFLX1-1597046": return "volume-2";
            case "OPUS4A-125848": return "wand-sparkles";
            case "OPUS4A-217900":
            case "OPUS4A-125860": return "shield-check";
            case "NFLX1-1589252":
            case "NFLX1-1589260":
            case "EFRES-4":
            case "EFRES-8":
            case "NFLX1-1589264": return "puzzle";
            case "OPUS4A-211874":
            case "OPUS4A-125854": return "video";
            case "OPUS4A-125857": return "circle-question-mark";
            case "OPUS4A-125863": return "maximize-2";
            case "OPUS4A-174739":
            case "OPUS4A-174772":
            case "OPUS4A-174776":
            case "OPUS4A-174780": return "info";
            case "OPUS4A-174742": return "message-square";
            case "OPUS4A-125870": return "power";
            case "OPUS4A-212034": return "unplug";
            case "OPUS4A-174795": return "undo-2";
            case "OPUS4A-174206": return "sparkles";
            case "OPUS4A-174207": return "rotate-ccw-clock";
            case "OPUS4A-126044": return "star";
            case "OPUS4A-126037": return "timer";
            case "OPUS4A-126041": return "triangle-exclamation-point";
            case "OPUS4A-174340":
            case "OPUS4A-174409":
            case "OPUS4A-174768": return "file-text";
            case "OPUS4A-211881": return "map-pin";
            default: return "circle-dot";
        }
    }
}
