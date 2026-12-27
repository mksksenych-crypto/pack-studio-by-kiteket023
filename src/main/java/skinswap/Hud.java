package skinswap;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/** Настройки меню и индикаторы FunTime на экране. */
public class Hud {
    /** name -> кусок названия; sphere = голова игрока, иначе тотем */
    record Ft(String name, String key, boolean sphere) {}
    static final List<Ft> ALL = new ArrayList<>();
    static {
        String[] t = {"Крушителя=крушител", "Карателя=карател", "Ярости=ярост", "Вихря=вихр", "Тирана=тиран", "Раздора=раздор", "Мрака=мрак", "Демона=демон"};
        String[] s = {"Гармонии=гармони", "Гидры=гидр", "Андромеды=андромед", "Пандоры=пандор", "Титана=титан", "Аполлона=аполлон", "Астрея=астре", "Осириса=осирис", "Химеры=химер"};
        for (String e : t) ALL.add(new Ft("Талисман " + e.split("=")[0], e.split("=")[1], false));
        for (String e : s) ALL.add(new Ft("Сфера " + e.split("=")[0], e.split("=")[1], true));
    }

    static class Config { Set<String> on = new HashSet<>(); int theme = 0; }
    static Config config = new Config();
    static final java.nio.file.Path FILE = Packs.DIR.resolve("hud.json");

    static void load() {
        try { if (Files.exists(FILE)) config = new Gson().fromJson(Files.readString(FILE), Config.class); }
        catch (Exception e) { e.printStackTrace(); }
    }

    static void save() {
        try { Files.createDirectories(Packs.DIR); Files.writeString(FILE, new Gson().toJson(config)); }
        catch (IOException e) { e.printStackTrace(); }
    }

    static void register() {
        load();
        HudRenderCallback.EVENT.register((g, tick) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.options.hudHidden) return;
            var inv = mc.player.getInventory();
            int y = 40;
            for (Ft ft : ALL) {
                if (!config.on.contains(ft.name())) continue;
                ItemStack found = null;
                boolean held = false;
                for (int i = 0; i < inv.size(); i++) {
                    ItemStack s = inv.getStack(i);
                    if (!s.isOf(ft.sphere() ? Items.PLAYER_HEAD : Items.TOTEM_OF_UNDYING)) continue;
                    if (!s.getName().getString().toLowerCase().contains(ft.key())) continue;
                    boolean off = s == mc.player.getOffHandStack();
                    if (found == null || off) found = s;
                    held |= off;
                }
                if (found == null) continue;
                g.fill(4, y, 134, y + 20, held ? 0xC0205A2A : 0x90101016);
                g.drawItem(found, 6, y + 2);
                g.drawStackOverlay(mc.textRenderer, found, 6, y + 2);
                g.drawTextWithShadow(mc.textRenderer, ft.name(), 26, y + 6, 0xFFFFFFFF);
                y += 22;
            }
        });
    }
}
