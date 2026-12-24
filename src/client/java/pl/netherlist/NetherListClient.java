
package pl.netherlist;
 
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.enchantment.Enchantments;
import org.lwjgl.glfw.GLFW;
 
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
 
public class NetherListClient implements ClientModInitializer {
    record Seen(String name, ItemStack[] gear, long time) {}
 
    static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    static final Map<String, Seen> visible = new LinkedHashMap<>();
    static final Map<String, Seen> gone = new LinkedHashMap<>();
    static final int[] ACCENTS = {0xFFFFAA00, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFF5599FF};
    static final int[] BACKS = {0xE0181818, 0xE0101830, 0xE0241030, 0x90000000};
    static int accent = 0, back = 0;
    private static Object lastLevel;
 
    @Override
    public void onInitializeClient() {
        load();
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Otwórz Ana Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "Ana Radar"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != lastLevel) { // inny świat = czyścimy listy
                lastLevel = client.level;
                visible.clear();
                gone.clear();
            }
            if (client.level == null || client.player == null) return;
 
            Set<String> present = new HashSet<>();
            Map<String, Seen> now = new LinkedHashMap<>();
            for (Player p : client.level.players()) {
                if (p == client.player) continue;
                String name = p.getGameProfile().getName();
                present.add(name);
                gone.remove(name);
                ItemStack[] gear = new ItemStack[SLOTS.length];
                for (int i = 0; i < SLOTS.length; i++) gear[i] = p.getItemBySlot(SLOTS[i]);
                if (goodArmor(gear)) now.put(name, new Seen(name, gear, System.currentTimeMillis()));
            }
            visible.forEach((name, seen) -> {
                if (!present.contains(name)) {
                    gone.put(name, new Seen(name, seen.gear(), System.currentTimeMillis()));
                }
            });
            visible.clear();
            visible.putAll(now);
 
            while (key.consumeClick()) client.setScreen(new RadarScreen());
        });
    }
 
    static boolean goodArmor(ItemStack[] g) {
        for (int i = 0; i < 4; i++) {
            ItemStack a = g[i];
            if (a.is(Items.NETHERITE_HELMET) || a.is(Items.NETHERITE_CHESTPLATE)
                    || a.is(Items.NETHERITE_LEGGINGS) || a.is(Items.NETHERITE_BOOTS)
                    || a.is(Items.DIAMOND_HELMET) || a.is(Items.DIAMOND_CHESTPLATE)
                    || a.is(Items.DIAMOND_LEGGINGS) || a.is(Items.DIAMOND_BOOTS)) return true;
        }
        return false;
    }
 
    static Path config() {
        return FabricLoader.getInstance().getConfigDir().resolve("anaradar.txt");
    }
 
    static void load() {
        try {
            String[] s = Files.readString(config()).trim().split(",");
            accent = Math.floorMod(Integer.parseInt(s[0]), ACCENTS.length);
            back = Math.floorMod(Integer.parseInt(s[1]), BACKS.length);
        } catch (Exception ignored) { } // brak pliku = domyślne kolory
    }
 
    static void save() {
        try {
            Files.writeString(config(), accent + "," + back);
        } catch (Exception ignored) { }
    }
 
    static class Flat extends AbstractButton {
        private final Runnable action;
        private final boolean selected;
 
        Flat(String label, int x, int y, int w, boolean selected, Runnable action) {
            super(x, y, w, 18, Component.literal(label));
            this.action = action;
            this.selected = selected;
        }
 
        @Override
        public void onPress() { action.run(); }
 
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int c = ACCENTS[accent];
            g.fill(getX(), getY(), getX() + width, getY() + height,
                    selected ? c : isHoveredOrFocused() ? 0xFF505050 : 0xFF303030);
            g.renderOutline(getX(), getY(), width, height, c);
            g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                    getX() + width / 2, getY() + 5, selected ? 0xFF000000 : 0xFFFFFFFF);
        }
 
        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
 
    static class RadarScreen extends Screen {
        private static final int ROW = 36, W = 320, TOP = 56;
        private static boolean goneTab;
        private int page, perPage, left;
        private List<Seen> list = List.of();
        private String shown = "";
 
        RadarScreen() {
            super(Component.literal("ANA RADAR"));
        }
 
        private List<Seen> current() {
            List<Seen> l = new ArrayList<>((goneTab ? gone : visible).values());
            if (goneTab) l.sort(Comparator.comparingLong(Seen::time).reversed());
            return l;
        }
 
        private static String names(List<Seen> l) {
            return String.join(",", l.stream().map(Seen::name).toList());
        }
 
        @Override
        protected void init() {
            list = current();
            shown = names(list);
            left = width / 2 - W / 2;
            perPage = Math.max(1, Math.min(5, (height - 90) / ROW));
            int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
            page = Math.max(0, Math.min(page, pages - 1));
 
            add("Radar", left + 8, 32, 60, !goneTab, () -> { goneTab = false; page = 0; });
            add("Zniknięci gracze", left + 72, 32, 104, goneTab, () -> { goneTab = true; page = 0; });
            add("Kolor", left + W - 98, 32, 44, false, () -> { accent = (accent + 1) % ACCENTS.length; save(); });
            add("Tło", left + W - 50, 32, 42, false, () -> { back = (back + 1) % BACKS.length; save(); });
 
            for (int i = 0; i < perPage && page * perPage + i < list.size(); i++) {
                String nick = list.get(page * perPage + i).name();
                int y = TOP + 8 + i * ROW;
                add("TPA", left + W - 92, y, 40, false, () -> command("tpa " + nick));
                add("Stats", left + W - 48, y, 40, false, () -> command("stats " + nick));
            }
 
            int bottom = TOP + perPage * ROW + 2;
            add("<", left + 8, bottom, 30, false, () -> page--);
            add(">", left + W - 38, bottom, 30, false, () -> page++);
            if (goneTab) add("Wyczyść", width / 2 - 35, bottom, 70, false, gone::clear);
        }
 
        private void add(String label, int x, int y, int w, boolean selected, Runnable action) {
            addRenderableWidget(new Flat(label, x, y, w, selected, () -> {
                action.run();
                if (minecraft.screen == this) rebuildWidgets();
            }));
        }
 
        private void command(String cmd) {
            var player = minecraft.player;
            minecraft.setScreen(null);
            player.connection.sendCommand(cmd);
        }
 
        @Override
        public void tick() {
            if (!names(current()).equals(shown)) rebuildWidgets();
        }
 
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int h = TOP + perPage * ROW + 26 - 8;
            g.fill(left, 8, left + W, 8 + h, BACKS[back]);
            g.fill(left, 8, left + W, 28, 0xFF252525);
            g.fill(left, 28, left + W, 30, ACCENTS[accent]);
            g.renderOutline(left, 8, W, h, ACCENTS[accent]);
        }
 
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            g.drawCenteredString(font, title, width / 2, 14, ACCENTS[accent]);
 
            for (int i = 0; i < perPage && page * perPage + i < list.size(); i++) {
                Seen s = list.get(page * perPage + i);
                int y = TOP + i * ROW;
                String label = s.name();
                if (goneTab) label += "  (" + (System.currentTimeMillis() - s.time()) / 1000 + " s temu)";
                g.drawString(font, label, left + 8, y, ACCENTS[accent]);
 
                for (int j = 0; j < SLOTS.length; j++) {
                    ItemStack stack = s.gear()[j];
                    if (stack.isEmpty()) continue;
                    int x = left + 8 + j * 20 + (j >= 4 ? 8 : 0);
                    g.renderItem(stack, x, y + 10);
                    g.drawString(font, enchant(stack), x + 2, y + 27, 0xFFFFFF55);
                }
                ItemStack hand = s.gear()[4];
                if (hand.getItem() instanceof SwordItem && hand.isDamageableItem()) {
                    int percent = 100 * (hand.getMaxDamage() - hand.getDamageValue()) / hand.getMaxDamage();
                    g.drawString(font, percent + "%", left + 140, y + 14, 0xFFFFAA00);
                }
            }
            if (list.isEmpty()) {
                g.drawCenteredString(font, goneTab ? "Nikt jeszcze nie zniknął" : "Nikogo w pobliżu",
                        width / 2, TOP + 8, 0xFFAAAAAA);
            }
        }
 
        static String enchant(ItemStack stack) {
            for (var e : stack.getEnchantments().entrySet()) {
                if (e.getKey().is(Enchantments.PROTECTION)) return "P" + e.getIntValue();
                if (e.getKey().is(Enchantments.SHARPNESS)) return "S" + e.getIntValue();
            }
            return "";
        }
 
        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
 
