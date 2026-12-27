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

    /** предмет -> поворот цвета в градусах */
    static Map<String, Integer> hue = new LinkedHashMap<>();
    static final Path HUE = DIR.resolve("colors.json");
    static final Map<String, String> GUI = new LinkedHashMap<>();
    static {
        for (String n : "inventory crafting_table generic_54 shulker_box furnace anvil enchanting_table brewing_stand".split(" "))
            GUI.put("gui_" + n, "textures/gui/container/" + n + ".png");
        GUI.put("gui_hotbar", "textures/gui/sprites/hud/hotbar.png");
        GUI.put("gui_crosshair", "textures/gui/sprites/hud/crosshair.png");
    }

    static void load() {
        try {
            Files.createDirectories(STORE);
            if (Files.exists(SAVE)) selection = new Gson().fromJson(Files.readString(SAVE),
                new TypeToken<LinkedHashMap<String, String>>() {}.getType());
            if (Files.exists(HUE)) hue = new Gson().fromJson(Files.readString(HUE),
                new TypeToken<LinkedHashMap<String, Integer>>() {}.getType());
        } catch (Exception e) { e.printStackTrace(); }
    }

    static BufferedImage shift(BufferedImage in, int degrees) {
        var out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) for (int x = 0; x < in.getWidth(); x++) {
            int c = in.getRGB(x, y);
            float[] v = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
            out.setRGB(x, y, (c & 0xFF000000) | (java.awt.Color.HSBtoRGB(v[0] + degrees / 360f, v[1], v[2]) & 0xFFFFFF));
        }
        return out;
    }

    static byte[] png(BufferedImage img) throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        return bytes.toByteArray();
    }

    /** Перекрашивает текстуру в нашем паке; если её там нет, берёт ванильную. */
    static void tint(String path, int degrees) throws IOException {
        Path p = OUT.resolve(A + path);
        BufferedImage img = Files.exists(p) ? image(Files.readAllBytes(p)) : vanilla(path);
        if (img != null) write(A + path, png(shift(img, degrees)));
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
        /** Первая текстура модели предмета, если обычной иконки в паке нет. */
        byte[] modelTexture(String item) throws IOException {
            byte[] data = read(A + "models/item/" + item + ".json");
            if (data == null) return null;
            var model = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!model.has("textures")) return null;
            for (var e : model.getAsJsonObject("textures").entrySet()) {
                String ref = e.getValue().getAsString();
                String[] r = ref.contains(":") ? ref.split(":", 2) : new String[]{"minecraft", ref};
                byte[] png = read("assets/" + r[0] + "/textures/" + r[1] + ".png");
                if (png != null) return png;
            }
            return null;
        }
        public void close() throws IOException { zip.close(); }
    }

    static final Map<String, String> OLD = new HashMap<>();
    static {
        String names = "totem_of_undying=totem golden_apple=apple_golden golden_carrot=carrot_golden bow=bow_standby fishing_rod=fishing_rod_uncast "
            + "cooked_beef=beef_cooked cooked_porkchop=porkchop_cooked cooked_chicken=chicken_cooked cooked_mutton=mutton_cooked cooked_cod=fish_cod_cooked "
            + "cooked_salmon=fish_salmon_cooked baked_potato=potato_baked melon_slice=melon ender_eye=ender_eye firework_rocket=fireworks water_bucket=bucket_water "
            + "lava_bucket=bucket_lava experience_bottle=experience_bottle book=book_normal enchanted_book=book_enchanted "
            + "grass_block_top=grass_top grass_block_side=grass_side oak_planks=planks_oak oak_log=log_oak oak_log_top=log_oak_top cobweb=web white_wool=wool_colored_white";
        for (String pair : names.split(" ")) { String[] kv = pair.split("="); OLD.put(kv[0], kv[1]); }
    }
    static final List<String> SKY = List.of("sun", "moon_phases", "clouds", "end_sky", "rain");
    static final Map<String, String[]> BLOCKS = new LinkedHashMap<>();
    static {
        for (String b : "stone cobblestone dirt sand oak_planks obsidian crying_obsidian netherrack end_stone glass bedrock cobweb white_wool diamond_ore iron_ore gold_ore emerald_ore diamond_block gold_block iron_block netherite_block".split(" "))
            BLOCKS.put(b, new String[]{b});
        BLOCKS.put("grass_block", new String[]{"grass_block_top", "grass_block_side"});
        BLOCKS.put("oak_log", new String[]{"oak_log", "oak_log_top"});
        BLOCKS.put("tnt", new String[]{"tnt_side", "tnt_top", "tnt_bottom"});
        BLOCKS.put("crafting_table", new String[]{"crafting_table_top", "crafting_table_side", "crafting_table_front"});
        BLOCKS.put("ancient_debris", new String[]{"ancient_debris_side", "ancient_debris_top"});
    }

    static String[] both(String dir, String oldDir, String name) {
        String old = OLD.getOrDefault(name, name.replace("golden_", "gold_").replace("wooden_", "wood_"));
        return new String[]{A + "textures/" + dir + "/" + name + ".png", A + "textures/" + oldDir + "/" + old + ".png"};
    }

    /** Где в паке искать картинку для предмета, блока или неба. */
    static String[] texturePaths(String id) {
        if (GUI.containsKey(id)) return new String[]{A + GUI.get(id)};
        if (SKY.contains(id)) return new String[]{A + "textures/environment/" + id + ".png"};
        if (BLOCKS.containsKey(id)) return both("block", "blocks", BLOCKS.get(id)[0]);
        String[] i = both("item", "items", id), b = both("block", "blocks", id);
        return new String[]{i[0], i[1], b[0], b[1]};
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
        composite(material, layer, "");
        if (material.equals("leather")) composite(material, layer, "_overlay");
    }

    static void composite(String material, int layer, String suffix) throws IOException {
        String dir = layer == 1 ? "humanoid" : "humanoid_leggings";
        String target = "textures/entity/equipment/" + dir + "/" + material + suffix + ".png";
        String old = material.equals("turtle_scute") ? "turtle" : material;
        BufferedImage result = vanilla(target);
        if (result == null) return;
        boolean changed = false;
        String prefix = material.equals("gold") ? "golden" : old;
        String[] parts = layer == 1 ? new String[]{"helmet", "chestplate", "boots"} : new String[]{"leggings"};
        for (String part : parts) {
            String name = selection.get(prefix + "_" + part);
            if (name != null && !list().contains(name)) name = null;
            Integer d = hue.get(prefix + "_" + part);
            if (name == null && d == null) continue;
            BufferedImage src = vanilla(target);
            if (name != null) try (Pack pack = new Pack(name)) {
                src = image(pack.read(A + target, A + "textures/models/armor/" + old + "_layer_" + layer + suffix + ".png"));
            }
            if (src != null) {
                if (d != null) src = shift(src, d);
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
            Files.writeString(HUE, new Gson().toJson(hue));
            if (Files.exists(OUT)) try (var s = Files.walk(OUT)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":46,\"description\":\"SkinSwap\"}}".getBytes(StandardCharsets.UTF_8));
            for (var e : selection.entrySet()) {
                String item = e.getKey();
                if (!list().contains(e.getValue())) continue;
                try (Pack pack = new Pack(e.getValue())) {
                    if (GUI.containsKey(item)) {
                        copyTexture(pack, texturePaths(item), A + GUI.get(item));
                        if (item.equals("gui_hotbar") && pack.read(A + GUI.get(item)) == null) {
                            BufferedImage old = image(pack.read(A + "textures/gui/widgets.png"));
                            if (old != null) write(A + GUI.get(item), png(old.getSubimage(0, 0, old.getWidth() * 182 / 256, old.getHeight() * 22 / 256)));
                        }
                        continue;
                    }
                    if (SKY.contains(item)) { copyTexture(pack, texturePaths(item), texturePaths(item)[0]); continue; }
                    if (BLOCKS.containsKey(item)) {
                        for (String t : BLOCKS.get(item)) copyTexture(pack, both("block", "blocks", t), A + "textures/block/" + t + ".png");
                        continue;
                    }
                    if (item.startsWith("leather_")) copyTexture(pack, texturePaths(item + "_overlay"), A + "textures/item/" + item + "_overlay.png");
                    copyTexture(pack, both("item", "items", item), A + "textures/item/" + item + ".png");
                    copyTexture(pack, both("block", "blocks", item), A + "textures/block/" + item + ".png");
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
            for (var e : hue.entrySet()) {
                String id = e.getKey(); int d = e.getValue();
                if (GUI.containsKey(id)) tint(GUI.get(id), d);
                else if (SKY.contains(id)) tint("textures/environment/" + id + ".png", d);
                else if (BLOCKS.containsKey(id)) for (String t : BLOCKS.get(id)) tint("textures/block/" + t + ".png", d);
                else {
                    tint("textures/item/" + id + ".png", d);
                    Path own = OUT.resolve(A + "textures/item/skinswap/" + id);
                    if (Files.exists(own)) try (var files = Files.list(own)) {
                        for (Path f : files.filter(f -> f.toString().endsWith(".png")).toList())
                            tint("textures/item/skinswap/" + id + "/" + f.getFileName(), d);
                    }
                }
            }
            for (String m : new String[]{"netherite", "diamond", "iron", "gold", "chainmail", "leather", "turtle_scute"}) { armor(m, 1); armor(m, 2); }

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
