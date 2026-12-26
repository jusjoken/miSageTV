import java.io.BufferedReader;
import java.io.InputStreamReader;
import mistv.MenuIcons;

public final class GemstoneIconLookup {
    public static void main(String[] args) throws Exception {
        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, "UTF-8"))) {
            String id;
            while ((id = input.readLine()) != null)
                System.out.println(id + "\t" + MenuIcons.image("Root/" + id));
        }
    }
}
