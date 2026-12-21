package pl.iceboatbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class BotConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("iceboatbot.json");

    public boolean hasWaypoint = false;
    public double wpX, wpY, wpZ;
    /** Fragment nazwy NPC (puste = najblizszy). */
    public String npcName = "";
    /** Teksty z czatu/actionbara oznaczajace start rundy, oddzielone przecinkiem. Puste = start gdy siedzisz w lodce. */
    public String startTrigger = "";
    public boolean autoRepeat = false;
    public double npcRadius = 4.0;

    // ---- ustawienia jazdy (edytuj w config/iceboatbot.json) ----
    /** Ile blokow do przodu bot skanuje tor. */
    public double lookAhead = 40.0;
    /** Zapas po bokach lodki (w blokach) - im wiekszy, tym dalej od scian. */
    public double clearance = 0.85;
    /** Jak mocno bot skreca lodke w strone celu (wzmocnienie regulatora). */
    public double turnGain = 0.2;
    /** Maks. predkosc obrotu lodki w stopniach na tick. */
    public double maxYawRate = 6.0;
    /** Ile razy bardziej przekreca lodke wzgledem kierunku jazdy (lod = poslizg). */
    public double leadGain = 2.5;
    /** Limit predkosci w blokach/tick (0 = bez limitu; ~2.0 to max na lodzie, ~3.6 na blue ice). */
    public double maxSpeed = 0.0;
    /** Pokazuje dane jazdy na actionbarze (do strojenia). */
    public boolean debug = false;

    public static BotConfig INSTANCE = load();

    public static BotConfig load() {
        try {
            if (Files.exists(FILE)) {
                BotConfig c = GSON.fromJson(Files.readString(FILE), BotConfig.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new BotConfig();
    }

    public void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
