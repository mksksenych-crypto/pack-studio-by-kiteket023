package skinswap;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class Packs {
    static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("skinswap");
    static final Path STORE = DIR.resolve("packs");
    static final Path OUT = FabricLoader.getInstance().getGameDir().resolve("resourcepacks/skinswap_selected");
    static final Path SAVE = DIR.resolve("selection.json");
    static final String A = "assets/minecraft/";
    /** предмет -> название пака */
    static Map<String, String> selection = new LinkedHashMap<>();

    static void load() {
        try {
            Files.createDirectories(STORE);
            if (Files.exists(SAVE)) selection = new Gson().fromJson(Files.readString(SAVE),
                new TypeToken<LinkedHashMap<String, String>>() {}.getType());
        } catch (Exception e) { e.printStackTrace(); }
    }

    static List<String> list() {
        try (var s = Files.list(STORE)) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.toLowerCase().endsWith(".zip")).sorted().toList();
        } catch (IOException e) { return List.of(); }
    }

    static int importZips(List<Path> files) {
        int n = 0;
        for (Path f : files) {
            if (!f.toString().toLowerCase().endsWith(".zip")) continue;
            try { Files.copy(f, STORE.resolve(f.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING); n++; }
            catch (IOException e) { e.printStackTrace(); }
        }
        return n;
    }

    /** Открытый пак. Понимает архивы, где assets лежит во вложенной папке. */
    static class Pack implements Closeable {
        final ZipFile zip;
        String root = "";
        Pack(String name) throws IOException {
            File f = STORE.resolve(name).toFile();
            ZipFile z;
            try { z = new ZipFile(f, StandardCharsets.UTF_8); }
            catch (IOException e) { z = new ZipFile(f, Charset.forName("CP437")); }
            zip = z;
            var it = zip.entries();
            while (it.hasMoreElements()) {
                String n = it.nextElement().getName();
                int i = n.indexOf(A);
                if (i >= 0) { root = n.substring(0, i); break; }
            }
        }
        byte[] read(String... paths) throws IOException {
            for (String p : paths) {
                ZipEntry e = zip.getEntry(root + p);
                if (e != null) try (var in = zip.getInputStream(e)) { return in.readAllBytes(); }
            }
            return null;
        }
        public void close() throws IOException { zip.close(); }
    }

    /** Пути текстуры предмета: новый формат и старый (1.8–1.12). */
    static String[] texturePaths(String item) {
        String old = item.replace("golden_", "gold_").replace("wooden_", "wood_");
        if (item.equals("totem_of_undying")) old = "totem";
        if (item.equals("golden_apple")) old = "apple_golden";
        if (item.equals("golden_carrot")) old = "carrot_golden";
        if (item.equals("cooked_beef")) old = "beef_cooked";
        if (item.equals("bow")) old = "bow_standby";
        return new String[]{A + "textures/item/" + item + ".png", A + "textures/items/" + old + ".png"};
    }

    static void write(String path, byte[] data) throws IOException {
        if (data == null) return;
        Path p = OUT.resolve(path);
        Files.createDirectories(p.getParent());
        Files.write(p, data);
    }

    static void copyTexture(Pack pack, String[] from, String to) throws IOException {
        for (String f : from) {
            byte[] png = pack.read(f);
            if (png == null) continue;
            write(to, png);
            write(to + ".mcmeta", pack.read(f + ".mcmeta"));
            return;
        }
    }

    static String modelPath(String ref) {
        String[] s = ref.contains(":") ? ref.split(":", 2) : new String[]{"minecraft", ref};
        return "assets/" + s[0] + "/models/" + s[1] + ".json";
    }

    /** Переносит 3D-модель пака вместе с родителями и текстурами. */
    static void copyModel(Pack pack, String item) throws IOException {
        byte[] data = pack.read(A + "models/item/" + item + ".json");
        if (data == null) return;
        JsonObject model = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        for (int depth = 0; depth < 8 && model.has("parent"); depth++) {
            byte[] pd = pack.read(modelPath(model.get("parent").getAsString()));
            if (pd == null) break;
            JsonObject parent = JsonParser.parseString(new String(pd, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject tex = parent.has("textures") ? parent.getAsJsonObject("textures") : new JsonObject();
            if (model.has("textures")) for (var e : model.getAsJsonObject("textures").entrySet()) tex.add(e.getKey(), e.getValue());
            model.entrySet().forEach(e -> { if (!e.getKey().equals("parent") && !e.getKey().equals("textures")) parent.add(e.getKey(), e.getValue()); });
            parent.add("textures", tex);
            model = parent;
        }
        if (!model.has("elements")) return; // обычный плоский предмет: хватит текстуры
        model.remove("overrides");
        if (model.has("textures")) {
            JsonObject tex = model.getAsJsonObject("textures");
            int i = 0;
            for (String k : new ArrayList<>(tex.keySet())) {
                String ref = tex.get(k).getAsString();
                if (ref.startsWith("#")) continue;
                String[] s = ref.contains(":") ? ref.split(":", 2) : new String[]{"minecraft", ref};
                String src = "assets/" + s[0] + "/textures/" + s[1] + ".png";
                if (pack.read(src) == null) continue;
                String name = "item/skinswap/" + item + "/" + i++;
                copyTexture(pack, new String[]{src}, A + "textures/" + name + ".png");
                tex.addProperty(k, "minecraft:" + name);
            }
        }
        write(A + "models/item/" + item + ".json", model.toString().getBytes(StandardCharsets.UTF_8));
    }

    static BufferedImage image(byte[] data) throws IOException {
        return data == null ? null : ImageIO.read(new ByteArrayInputStream(data));
    }

    static BufferedImage vanilla(String path) throws IOException {
        var in = MinecraftClient.getInstance().getDefaultResourcePack()
            .open(ResourceType.CLIENT_RESOURCES, Identifier.ofVanilla(path));
        if (in == null) return null;
        try (var s = in.get()) { return ImageIO.read(s); }
    }

    /** Вставляет прямоугольник брони (в координатах 64x32) из src в base. */
    static BufferedImage paste(BufferedImage base, BufferedImage src, int x, int y, int w, int h) {
        int width = Math.max(base.getWidth(), src.getWidth()), height = width / 2;
        var out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(base, 0, 0, width, height, null);
        int k = width / 64;
        g.setComposite(java.awt.AlphaComposite.Src);
        g.setClip(x * k, y * k, w * k, h * k);
        g.drawImage(src, 0, 0, width, height, null);
        g.dispose();
        return out;
    }

    static void armor(String material, int layer) throws IOException {
        String dir = layer == 1 ? "humanoid" : "humanoid_leggings";
        String target = "textures/entity/equipment/" + dir + "/" + material + ".png";
        String old = material.equals("golden") ? "gold" : material;
        BufferedImage result = vanilla(target);
        if (result == null) return;
        boolean changed = false;
        String[] parts = layer == 1 ? new String[]{"helmet", "chestplate", "boots"} : new String[]{"leggings"};
        for (String part : parts) {
            String name = selection.get((material.equals("gold") ? "golden" : material) + "_" + part);
            if (name == null) continue;
            try (Pack pack = new Pack(name)) {
                String gold = material.equals("gold") ? "gold" : old;
                BufferedImage src = image(pack.read(A + target, A + "textures/models/armor/" + gold + "_layer_" + layer + ".png"));
                if (src == null) continue;
                int[] r = switch (part) {
                    case "helmet" -> new int[]{0, 0, 64, 16};
                    case "chestplate" -> new int[]{16, 16, 48, 16};
                    case "boots" -> new int[]{0, 16, 16, 16};
                    default -> new int[]{0, 0, 64, 32};
                };
                result = paste(result, src, r[0], r[1], r[2], r[3]);
                changed = true;
            }
        }
        if (!changed) return;
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(result, "png", bytes);
        write(A + target, bytes.toByteArray());
    }

    /** Пересобирает наш ресурспак из выбранного и включает его. */
    static void apply() {
        try {
            Files.createDirectories(DIR);
            Files.writeString(SAVE, new Gson().toJson(selection));
            if (Files.exists(OUT)) try (var s = Files.walk(OUT)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":46,\"description\":\"SkinSwap\"}}".getBytes(StandardCharsets.UTF_8));
            for (var e : selection.entrySet()) {
                String item = e.getKey();
                if (!list().contains(e.getValue())) continue;
                try (Pack pack = new Pack(e.getValue())) {
                    copyTexture(pack, texturePaths(item), A + "textures/item/" + item + ".png");
                    if (item.equals("bow")) for (int i = 0; i < 3; i++)
                        copyTexture(pack, texturePaths("bow_pulling_" + i), A + "textures/item/bow_pulling_" + i + ".png");
                    if (item.equals("crossbow")) for (String t : new String[]{"standby", "pulling_0", "pulling_1", "pulling_2", "arrow", "firework"})
                        copyTexture(pack, texturePaths("crossbow_" + t), A + "textures/item/crossbow_" + t + ".png");
                    if (item.equals("elytra")) copyTexture(pack,
                        new String[]{A + "textures/entity/equipment/wings/elytra.png", A + "textures/entity/elytra.png"},
                        A + "textures/entity/equipment/wings/elytra.png");
                    copyModel(pack, item);
                } catch (Exception ex) { ex.printStackTrace(); }
            }
            for (String m : new String[]{"netherite", "diamond", "iron", "gold"}) { armor(m, 1); armor(m, 2); }

            MinecraftClient mc = MinecraftClient.getInstance();
            ResourcePackManager manager = mc.getResourcePackManager();
            manager.scanPacks();
            String id = "file/skinswap_selected";
            if (!manager.getEnabledIds().contains(id)) {
                manager.enable(id);
                mc.options.refreshResourcePacks(manager);
            } else mc.reloadResources();
        } catch (Exception e) { e.printStackTrace(); }
    }
}
