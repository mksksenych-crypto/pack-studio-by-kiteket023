package skinswap;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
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
    static final String[] CATS = {"Оружие", "Инструменты", "Броня", "Еда", "Прочее", "Талисманы"};
    static final String[][] ITEMS = {
        {"netherite_sword", "diamond_sword", "iron_sword", "golden_sword", "bow", "crossbow", "trident", "mace"},
        {"netherite_pickaxe", "netherite_axe", "netherite_shovel", "netherite_hoe", "diamond_pickaxe", "diamond_axe"},
        {"netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots",
         "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots",
         "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots",
         "golden_helmet", "golden_chestplate", "golden_leggings", "golden_boots"},
        {"golden_apple", "golden_carrot", "cooked_beef"},
        {"ender_pearl", "elytra", "experience_bottle"},
        {"totem_of_undying"}};
    static final Map<String, Identifier> ICONS = new HashMap<>();
    static int cat = 0;
    static String item = "netherite_sword";
    int scroll = 0, left, top, w, h;

    public SwapScreen() { super(Text.literal("SkinSwap")); Packs.load(); }

    @Override protected void init() {
        w = Math.min(width - 20, 420); h = Math.min(height - 20, 250);
        left = (width - w) / 2; top = (height - h) / 2;
        for (int i = 0; i < CATS.length; i++) {
            int c = i;
            addDrawableChild(ButtonWidget.builder(Text.literal(CATS[i]), b -> { cat = c; item = ITEMS[c][0]; scroll = 0; })
                .dimensions(left + 6, top + 24 + i * 22, 80, 20).build());
        }
        int y = top + h - 26;
        button("Загрузить", left + 6, y, 80, this::openDialog);
        button("Сбросить", left + w - 184, y, 80, () -> Packs.selection.remove(item));
        button("Взять в игру", left + w - 98, y, 92, () -> { close(); Packs.apply(); });
    }

    void button(String label, int x, int y, int bw, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run()).dimensions(x, y, bw, 20).build());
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

    int cols() { return Math.max(1, (w - 98) / 58); }
    List<String> packs() { return Packs.list().stream().filter(p -> icon(p, item) != null).toList(); }

    // верхний ряд: предметы категории; ниже: карточки паков
    int itemCols() { return (w - 98) / 22; }
    int gridTop() { return top + 30 + ((ITEMS[cat].length - 1) / itemCols() + 1) * 22; }

    @Override public void renderBackground(DrawContext g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        g.fill(left, top, left + w, top + h, 0xF0141418);
        g.drawTextWithShadow(textRenderer, "SkinSwap", left + 8, top + 8, 0xFFFFA726);
        g.drawTextWithShadow(textRenderer, CATS[cat] + ": " + item.replace('_', ' '), left + 94, top + 8, 0xFFFFFFFF);
        for (int i = 0; i < ITEMS[cat].length; i++) {
            int x = left + 94 + i % itemCols() * 22, y = top + 22 + i / itemCols() * 22;
            g.fill(x, y, x + 20, y + 20, ITEMS[cat][i].equals(item) ? 0xFF8A5A1E : 0xFF26262C);
            var stack = new net.minecraft.item.ItemStack(net.minecraft.registry.Registries.ITEM.get(Identifier.ofVanilla(ITEMS[cat][i])));
            g.drawItem(stack, x + 2, y + 2);
        }
        List<String> list = packs();
        if (list.isEmpty()) g.drawTextWithShadow(textRenderer, "Нажми «Загрузить» или перетащи zip сюда", left + 94, gridTop() + 10, 0xFFAAAAAA);
        g.enableScissor(left + 92, gridTop(), left + w, top + h - 30);
        for (int i = 0; i < list.size(); i++) {
            int x = left + 94 + i % cols() * 58, y = gridTop() + i / cols() * 58 - scroll;
            String pack = list.get(i);
            g.fill(x, y, x + 54, y + 54, pack.equals(Packs.selection.get(item)) ? 0xFF8A5A1E : 0xFF26262C);
            // квадратный первый кадр, если текстура анимированная
            g.drawTexture(RenderLayer::getGuiTextured, icon(pack, item), x + 11, y + 4, 0, 0, 32, 32, 32, 32, 32, 32);
            g.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(pack.replace(".zip", ""), 52), x + 27, y + 42, 0xFFDDDDDD);
        }
        g.disableScissor();
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < ITEMS[cat].length; i++) {
            int x = left + 94 + i % itemCols() * 22, y = top + 22 + i / itemCols() * 22;
            if (mx >= x && mx < x + 20 && my >= y && my < y + 20) { item = ITEMS[cat][i]; scroll = 0; return true; }
        }
        if (my >= gridTop() && my < top + h - 30) {
            List<String> list = packs();
            for (int i = 0; i < list.size(); i++) {
                int x = left + 94 + i % cols() * 58, y = gridTop() + i / cols() * 58 - scroll;
                if (mx >= x && mx < x + 54 && my >= y && my < y + 54) { Packs.selection.put(item, list.get(i)); return true; }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int rows = (packs().size() + cols() - 1) / cols();
        scroll = Math.max(0, Math.min(Math.max(0, rows * 58 - (top + h - 30 - gridTop())), scroll - (int) (sy * 20)));
        return true;
    }
}
