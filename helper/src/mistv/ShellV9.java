package mistv;

/** Navigation bindings for the shared native-screen shell, without changing loaded V8 classes. */
public final class ShellV9 {
    private ShellV9() {}

    public static String focus(MenuModel model, String page) {
        if (model == null) return "Home";
        String symbol;
        if ("Guide".equals(page) || "TV".equals(page)) symbol = "OPUS4A-125532";
        else if ("Videos".equals(page)) symbol = "OPUS4A-125533";
        else if ("Music".equals(page)) symbol = "OPUS4A-125543";
        else if ("Photos".equals(page)) symbol = "OPUS4A-125544";
        else if ("Search".equals(page)) symbol = "OPUS4A-125545";
        else if ("Online".equals(page)) symbol = "OPUS4A-125546";
        else if ("Setup".equals(page)) symbol = "OPUS4A-125547";
        else return "Home";
        for (String key : model.items("Root"))
            if (key.endsWith("/" + symbol)) return key;
        return "Home";
    }
}
