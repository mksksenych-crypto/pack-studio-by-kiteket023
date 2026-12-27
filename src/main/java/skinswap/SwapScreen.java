package skinswap;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.*;

public class SwapScreen extends Screen {
    static final String[] CATS = {"Оружие", "Инструменты", "Броня", "Еда", "Прочее", "Талисманы", "Блоки", "Небо", "Меню", "Всё", "FunTime"};
    static final String[] CAT_ICONS = {"netherite_sword", "diamond_pickaxe", "netherite_chestplate", "golden_apple", "ender_pearl", "totem_of_undying", "grass_block", "sunflower", "crafting_table", "chest", "player_head"};
    static final List<List<String>> ITEMS = new ArrayList<>();
    static {
        String[] mats = {"netherite", "diamond", "iron", "golden", "stone", "wooden"};
        List<String> weapons = new ArrayList<>(), tools = new ArrayList<>(), armor = new ArrayList<>();
        for (String m : mats) {
            weapons.add(m + "_sword");
            for (String t : new String[]{"pickaxe", "axe", "shovel", "hoe"}) tools.add(m + "_" + t);
        }
        weapons.addAll(words("bow crossbow trident mace arrow"));
        tools.addAll(words("fishing_rod shears flint_and_steel brush spyglass"));
        for (String m : new String[]{"netherite", "diamond", "iron", "golden", "chainmail", "leather"})
            for (String p : new String[]{"helmet", "chestplate", "leggings", "boots"}) armor.add(m + "_" + p);
        armor.add("turtle_helmet");
        ITEMS.add(weapons); ITEMS.add(tools); ITEMS.add(armor);
        ITEMS.add(words("golden_apple golden_carrot apple carrot bread cooked_beef cooked_porkchop cooked_chicken cooked_mutton cooked_cod cooked_salmon baked_potato cookie melon_slice sweet_berries glow_berries pumpkin_pie chorus_fruit honey_bottle mushroom_stew"));
        ITEMS.add(words("ender_pearl ender_eye elytra experience_bottle firework_rocket snowball egg blaze_rod stick bone feather string gunpowder diamond emerald gold_ingot iron_ingot netherite_ingot nether_star book enchanted_book bucket water_bucket lava_bucket name_tag"));
        ITEMS.add(words("totem_of_undying"));
        ITEMS.add(new ArrayList<>(Packs.BLOCKS.keySet()));
        ITEMS.add(Packs.SKY);
        ITEMS.add(new ArrayList<>(Packs.GUI.keySet()));
        ITEMS.add(Registries.ITEM.getIds().stream().filter(i -> i.getNamespace().equals("minecraft") && !i.getPath().equals("air"))
            .map(Identifier::getPath).sorted().toList());
        ITEMS.add(List.of("totem_of_undying"));
    }
    static List<String> words(String s) { return Arrays.asList(s.split(" ")); }

    static final Identifier LOGO = Identifier.of("skinswap", "textures/gui/logo.png");
    static final int[] THEMES = {0xFFFF9F1C, 0xFFFF4D5A, 0xFFFF5CC8, 0xFFA066FF, 0xFF4D8DFF, 0xFF22CCDD, 0xFF4CD964, 0xFFE8E8E8};
    static int ACCENT = THEMES[0], ACTIVE;
    static final int CARD = 0xFF24242E, HOVER = 0xFF34343F;
    static final Map<String, Identifier> ICONS = new HashMap<>();
    static int cat = 0;
    static String item = "netherite_sword";
    record Hit(int x, int y, int w, int h, Runnable run) {}
    final List<Hit> hits = new ArrayList<>();
    boolean loading = false;
    int itemScroll = 0, packScroll = 0, left, top, w, h, mx, my;

    public SwapScreen() { super(Text.literal("SkinSwap")); Packs.load(); }

    void box(DrawContext g, int x, int y, int bw, int bh, int color) {
        g.fill(x + 2, y, x + bw - 2, y + bh, color);
        g.fill(x, y + 2, x + 2, y + bh - 2, color);
        g.fill(x + bw - 2, y + 2, x + bw, y + bh - 2, color);
    }

    static int shade(int c, float k) {
        return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
    }

    boolean over(int x, int y, int bw, int bh) { return mx >= x && mx < x + bw && my >= y && my < y + bh; }

    void button(DrawContext g, String label, int x, int y, int bw, int color, Runnable run) {
        box(g, x, y, bw, 18, over(x, y, bw, 18) ? HOVER : color);
        g.drawCenteredTextWithShadow(textRenderer, label, x + bw / 2, y + 5, 0xFFFFFFFF);
        hits.add(new Hit(x, y, bw, 18, run));
    }

    ItemStack stack(String id) {
        String shown = switch (id) {
            case "sun" -> "sunflower";
            case "moon_phases" -> "clock";
            case "clouds" -> "white_wool";
            case "end_sky" -> "ender_eye";
            case "rain" -> "water_bucket";
            case "gui_inventory" -> "player_head";
            case "gui_crafting_table" -> "crafting_table";
            case "gui_generic_54" -> "chest";
            case "gui_shulker_box" -> "shulker_box";
            case "gui_furnace" -> "furnace";
            case "gui_anvil" -> "anvil";
            case "gui_enchanting_table" -> "enchanting_table";
            case "gui_brewing_stand" -> "brewing_stand";
            case "gui_hotbar" -> "item_frame";
            case "gui_crosshair" -> "target";
            default -> id;
        };
        return new ItemStack(Registries.ITEM.get(Identifier.ofVanilla(shown)));
    }

    String title(String id) {
        return switch (id) {
            case "sun" -> "Солнце";
            case "moon_phases" -> "Луна";
            case "clouds" -> "Облака";
            case "end_sky" -> "Небо Края";
            case "rain" -> "Дождь";
            case "gui_inventory" -> "Инвентарь";
            case "gui_crafting_table" -> "Меню крафта";
            case "gui_generic_54" -> "Сундук";
            case "gui_hotbar" -> "Хотбар";
            case "gui_crosshair" -> "Прицел";
            default -> stack(id).getName().getString();
        };
    }

    @Override public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        mx = mouseX; my = mouseY;
        hits.clear();
        w = Math.min(width - 12, 460); h = Math.min(height - 12, 260);
        left = (width - w) / 2; top = (height - h) / 2;
        ACCENT = THEMES[Math.floorMod(Hud.config.theme, THEMES.length)];
        ACTIVE = shade(ACCENT, 0.38f);
        box(g, left - 1, top - 1, w + 2, h + 2, ACCENT);
        box(g, left, top, w, h, 0xFF15151C);
        g.fillGradient(left + 2, top + 2, left + w - 2, top + 34, shade(ACCENT, 0.25f), 0xFF15151C);
        for (int i = 0; i < THEMES.length; i++) {
            int t = i, x = left + 130 + i * 12;
            g.fill(x, top + 12, x + 10, top + 22, THEMES[i]);
            hits.add(new Hit(x, top + 12, 10, 10, () -> { Hud.config.theme = t; Hud.save(); }));
        }
        g.drawTexture(RenderLayer::getGuiTextured, LOGO, left + 8, top + 4, 0, 0, 28, 28, 28, 28);
        g.drawTextWithShadow(textRenderer, "PACK STUDIO", left + 42, top + 9, ACCENT);
        g.drawTextWithShadow(textRenderer, "by kiteket023", left + 42, top + 20, 0xFF9999A5);
        button(g, loading ? "< Назад" : "+ Загрузить", left + w - 90, top + 8, 82, ACTIVE, () -> loading = !loading);
        if (loading) drawLoading(g); else drawMain(g);
    }

    void drawLoading(DrawContext g) {
        int x = left + 12, y = top + 40, bw = w - 24;
        box(g, x, y, bw, 82, ACCENT);
        box(g, x + 1, y + 1, bw - 2, 80, CARD);
        g.drawTexture(RenderLayer::getGuiTextured, LOGO, left + w / 2 - 16, y + 6, 0, 0, 32, 32, 32, 32);
        g.drawCenteredTextWithShadow(textRenderer, "Перетащи сюда zip с ресурспаками", left + w / 2, y + 44, 0xFFFFFFFF);
        button(g, "Выбрать файлы", left + w / 2 - 55, y + 58, 110, ACTIVE, this::openDialog);
        List<String> list = Packs.list();
        g.drawTextWithShadow(textRenderer, "Загружено паков: " + list.size(), x, y + 90, 0xFF9999A5);
        int rows = Math.max(1, (h - 146) / 20), start = Math.min(packScroll / 20, Math.max(0, list.size() - rows));
        for (int i = start; i < Math.min(list.size(), start + rows); i++) {
            String name = list.get(i);
            int ry = y + 102 + (i - start) * 20;
            box(g, x, ry, bw - 24, 18, CARD);
            g.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(name, bw - 36), x + 6, ry + 5, 0xFFDDDDDD);
            button(g, "X", x + bw - 20, ry, 20, 0xFF5A1E1E, () -> {
                try { java.nio.file.Files.deleteIfExists(Packs.STORE.resolve(name)); } catch (java.io.IOException e) { e.printStackTrace(); }
            });
        }
    }

    void drawIndicators(DrawContext g) {
        int x = left + 100, cw = (w - 108) / 2;
        g.drawTextWithShadow(textRenderer, "Что показывать на экране", x, top + 38, ACCENT);
        int step = Math.min(20, (h - 58) / 9);
        for (int i = 0; i < Hud.ALL.size(); i++) {
            var ft = Hud.ALL.get(i);
            int bx = x + (ft.sphere() ? cw : 0), y = top + 50 + (ft.sphere() ? i - 8 : i) * step;
            boolean on = Hud.config.on.contains(ft.name());
            box(g, bx, y, cw - 4, step - 2, on ? ACTIVE : over(bx, y, cw - 4, step - 2) ? HOVER : CARD);
            g.drawTextWithShadow(textRenderer, textRenderer.trimToWidth((on ? "✔ " : "") + ft.name(), cw - 10), bx + 4, y + (step - 10) / 2, 0xFFEEEEEE);
            hits.add(new Hit(bx, y, cw - 4, step - 2, () -> { if (!Hud.config.on.remove(ft.name())) Hud.config.on.add(ft.name()); Hud.save(); }));
        }
    }

    void drawMain(DrawContext g) {
        int step = Math.min(24, (h - 40) / CATS.length);
        for (int i = 0; i < CATS.length; i++) {
            int c = i, y = top + 38 + i * step;
            box(g, left + 6, y, 88, step - 2, c == cat ? ACTIVE : over(left + 6, y, 88, step - 2) ? HOVER : CARD);
            g.drawItem(stack(CAT_ICONS[i]), left + 9, y + (step - 18) / 2);
            g.drawTextWithShadow(textRenderer, CATS[i], left + 28, y + (step - 10) / 2, 0xFFEEEEEE);
            hits.add(new Hit(left + 6, y, 88, step - 2, () -> { cat = c; item = ITEMS.get(c).get(0); itemScroll = 0; packScroll = 0; }));
        }
        if (cat == CATS.length - 1) { drawIndicators(g); return; }
        int ix = left + 100, iy = top + 38, ih = h - 68;
        List<String> items = ITEMS.get(cat);
        g.enableScissor(ix, iy, ix + 132, iy + ih);
        for (int i = 0; i < items.size(); i++) {
            String id = items.get(i);
            int x = ix + i % 6 * 22, y = iy + i / 6 * 22 - itemScroll;
            if (y + 20 < iy || y > iy + ih) continue;
            box(g, x, y, 20, 20, id.equals(item) ? ACCENT : over(x, y, 20, 20) ? HOVER : CARD);
            g.drawItem(stack(id), x + 2, y + 2);
            if (Packs.selection.containsKey(id) || Packs.hue.containsKey(id)) g.fill(x + 15, y + 1, x + 19, y + 5, 0xFF4CD964);
            if (y >= iy && y + 20 <= iy + ih) hits.add(new Hit(x, y, 20, 20, () -> { item = id; packScroll = 0; }));
        }
        g.disableScissor();

        int px = ix + 140, pw = left + w - 6 - px, cols = Math.max(1, pw / 58);
        g.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(title(item), pw), px, iy, ACCENT);
        List<String> list = Packs.list().stream().filter(p -> icon(p, item) != null).toList();
        if (list.isEmpty()) g.drawTextWithShadow(textRenderer, "Нет паков с этим", px, iy + 18, 0xFF9999A5);
        g.enableScissor(px, iy + 14, left + w, iy + ih - 16);
        for (int i = 0; i < list.size(); i++) {
            String pack = list.get(i);
            int x = px + i % cols * 58, y = iy + 14 + i / cols * 58 - packScroll;
            box(g, x, y, 54, 54, pack.equals(Packs.selection.get(item)) ? ACTIVE : over(x, y, 54, 54) ? HOVER : CARD);
            g.drawTexture(RenderLayer::getGuiTextured, icon(pack, item), x + 11, y + 4, 0, 0, 32, 32, 32, 32);
            g.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(pack.replace(".zip", ""), 50), x + 27, y + 42, 0xFFDDDDDD);
            if (y >= iy + 14 && y + 54 <= iy + ih - 16) hits.add(new Hit(x, y, 54, 54, () -> Packs.selection.put(item, pack)));
        }
        g.disableScissor();
        // полоска цвета: клик перекрашивает выбранный предмет
        String chosen = item;
        g.drawTextWithShadow(textRenderer, "Цвет", px, iy + ih - 11, 0xFF9999A5);
        int bx = px + 26, seg = Math.max(2, (pw - 30) / 24);
        for (int i = 0; i < 24; i++) {
            int deg = i * 15, x = bx + i * seg;
            boolean sel = Packs.hue.getOrDefault(chosen, 0) == deg;
            g.fill(x, iy + ih - (sel ? 15 : 12), x + seg, iy + ih - (sel ? 0 : 3),
                i == 0 ? 0xFFFFFFFF : 0xFF000000 | java.awt.Color.HSBtoRGB(deg / 360f, 0.8f, 1f));
            hits.add(new Hit(x, iy + ih - 14, seg, 14, () -> { if (deg == 0) Packs.hue.remove(chosen); else Packs.hue.put(chosen, deg); }));
        }
        button(g, "Сбросить", left + w - 184, top + h - 24, 80, CARD, () -> { Packs.selection.remove(item); Packs.hue.remove(item); });
        button(g, "Взять в игру", left + w - 98, top + h - 24, 92, shade(ACCENT, 0.7f), () -> { close(); Packs.apply(); });
    }

    void openDialog() {
        new Thread(() -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.zip")).flip();
                String res = TinyFileDialogs.tinyfd_openFileDialog("Выбери ресурспаки", "", filter, "ZIP", true);
                if (res != null) client.execute(() -> imported(Arrays.stream(res.split("\\|")).map(Path::of).toList()));
            }
        }, "skinswap-dialog").start();
    }

    void imported(List<Path> files) {
        Packs.importZips(files);
        ICONS.values().stream().filter(Objects::nonNull).forEach(client.getTextureManager()::destroyTexture);
        ICONS.clear();
    }

    @Override public void onFilesDropped(List<Path> paths) { imported(paths); }

    Identifier icon(String pack, String it) {
        String key = pack + "|" + it;
        if (ICONS.containsKey(key)) return ICONS.get(key);
        Identifier id = null;
        try (Packs.Pack p = new Packs.Pack(pack)) {
            byte[] data = p.read(Packs.texturePaths(it));
            if (data == null) data = p.modelTexture(it);
            var img = Packs.image(data);
            if (img != null && img.getHeight() > img.getWidth()) {
                var out = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(img.getSubimage(0, 0, img.getWidth(), img.getWidth()), "png", out);
                data = out.toByteArray();
            }
            if (data != null) {
                id = Identifier.of("skinswap", "icon/" + ICONS.size());
                client.getTextureManager().registerTexture(id,
                    new NativeImageBackedTexture(NativeImage.read(new ByteArrayInputStream(data))));
            }
        } catch (Exception e) { e.printStackTrace(); id = null; }
        ICONS.put(key, id);
        return id;
    }

    @Override public boolean mouseClicked(double x, double y, int btn) {
        mx = (int) x; my = (int) y;
        for (Hit hit : List.copyOf(hits)) if (over(hit.x(), hit.y(), hit.w(), hit.h())) { hit.run().run(); return true; }
        return super.mouseClicked(x, y, btn);
    }

    @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int d = (int) (sy * 20);
        if (!loading && x < left + 236) {
            int max = Math.max(0, (ITEMS.get(cat).size() + 5) / 6 * 22 - (h - 68));
            itemScroll = Math.max(0, Math.min(max, itemScroll - d));
        } else {
            int cols = Math.max(1, (w - 246) / 58);
            int max = loading ? Packs.list().size() * 20 : Math.max(0, (Packs.list().size() + cols - 1) / cols * 58 - (h - 82));
            packScroll = Math.max(0, Math.min(max, packScroll - d));
        }
        return true;
    }
}
