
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
 
    // Kolorystyka: para [akcent, drugi kolor karty] -- więcej do wyboru
    static final int[][] THEMES = {
            {0xFFFFAA00, 0xFF3A2A00}, // pomarańcz
            {0xFF55FF55, 0xFF153015}, // zielony
            {0xFF55FFFF, 0xFF0F2A2A}, // cyjan
            {0xFFFF5555, 0xFF301515}, // czerwony
            {0xFFFF55FF, 0xFF2A1530}, // róż
            {0xFF5599FF, 0xFF15213A}, // niebieski
            {0xFFFFFFFF, 0xFF202020}, // biały / mono
    };
    static final int[] BACKS = {0xE8101010, 0xE8181830, 0xE8301830, 0x90000000};
    static int theme = 0, back = 0;
    private static Object lastLevel;
 
    @Override
    public void onInitializeClient() {
        load();
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Otwórz Ana Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "Ana Radar"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != lastLevel) {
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
                if (!present.contains(name)) gone.put(name, new Seen(name, seen.gear(), System.currentTimeMillis()));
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
            theme = Math.floorMod(Integer.parseInt(s[0]), THEMES.length);
            back = Math.floorMod(Integer.parseInt(s[1]), BACKS.length);
        } catch (Exception ignored) { }
    }
 
    static void save() {
        try { Files.writeString(config(), theme + "," + back); } catch (Exception ignored) { }
    }
 
    static class Flat extends AbstractButton {
        private final Runnable action;
        private final boolean selected;
 
        Flat(String label, int x, int y, int w, int h, boolean selected, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.action = action;
            this.selected = selected;
        }
 
        @Override
        public void onPress() { action.run(); }
 
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int c = THEMES[theme][0];
            g.fill(getX(), getY(), getX() + width, getY() + height,
                    selected ? c : isHoveredOrFocused() ? 0xFF484848 : 0xFF2A2A2A);
            g.renderOutline(getX(), getY(), width, height, c);
            g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                    getX() + width / 2, getY() + (height - 8) / 2, selected ? 0xFF000000 : 0xFFEEEEEE);
        }
 
        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
    }
 
    static class RadarScreen extends Screen {
        private static final int CARD = 56, GAP = 6, W = 340, TOP = 60, PAD = 10;
        private static boolean goneTab;
        private int left, listH, maxScroll;
        private double scroll;
        private List<Seen> list = List.of();
        private String shown = "";
 
        RadarScreen() { super(Component.literal("ANA RADAR")); }
 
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
            listH = height - TOP - 36;
            int total = list.size() * (CARD + GAP);
            maxScroll = Math.max(0, total - listH);
            scroll = Math.min(scroll, maxScroll);
 
            add("Radar", left + PAD, 30, 66, !goneTab, () -> { goneTab = false; scroll = 0; });
            add("Zniknięci gracze", left + PAD + 70, 30, 112, goneTab, () -> { goneTab = true; scroll = 0; });
            add("Motyw", left + W - PAD - 98, 30, 46, false, () -> { theme = (theme + 1) % THEMES.length; save(); });
            add("Tło", left + W - PAD - 48, 30, 48, false, () -> { back = (back + 1) % BACKS.length; save(); });
            if (goneTab && !list.isEmpty())
                add("Wyczyść listę", left + W / 2 - 50, height - 26, 100, false, gone::clear);
 
            int y = TOP - (int) scroll;
            for (Seen s : list) {
                if (y + CARD >= TOP && y <= TOP + listH) {
                    String nick = s.name();
                    add("TPA", left + W - PAD - 92, y + 8, 40, false, () -> command("tpa " + nick));
                    add("Stats", left + W - PAD - 48, y + 8, 40, false, () -> command("stats " + nick));
                }
                y += CARD + GAP;
            }
        }
 
        private void add(String label, int x, int y, int w, boolean selected, Runnable action) {
            addRenderableWidget(new Flat(label, x, y, w, 20, selected, () -> {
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
        public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - sy * 20));
            rebuildWidgets();
            return true;
        }
 
        @Override
        public void tick() {
            if (!names(current()).equals(shown)) rebuildWidgets();
        }
 
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int theme0 = THEMES[theme][0], theme1 = THEMES[theme][1];
            int panelH = TOP + listH + 30;
            g.fill(left, 8, left + W, 8 + panelH, BACKS[back]);
            g.fill(left, 8, left + W, 28, theme1);
            g.fill(left, 28, left + W, 29, theme0);
            g.renderOutline(left, 8, W, panelH, theme0);
 
            g.enableScissor(left + PAD, TOP, left + W - PAD, TOP + listH);
            int y = TOP - (int) scroll;
            for (Seen s : list) {
                if (y + CARD >= TOP && y <= TOP + listH) {
                    g.fill(left + PAD, y, left + W - PAD, y + CARD, theme1);
                    g.renderOutline(left + PAD, y, W - PAD * 2, CARD, theme0);
                }
                y += CARD + GAP;
            }
            g.disableScissor();
 
            if (maxScroll > 0) {
                int barX = left + W - 6;
                g.fill(barX, TOP, barX + 4, TOP + listH, 0x50FFFFFF);
                int barH = Math.max(14, listH * listH / (listH + maxScroll));
                int barY = TOP + (int) ((listH - barH) * (scroll / (double) maxScroll));
                g.fill(barX, barY, barX + 4, barY + barH, theme0);
            }
        }
 
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int theme0 = THEMES[theme][0];
            g.drawCenteredString(font, title, width / 2, 14, theme0);
 
            g.enableScissor(left + PAD, TOP, left + W - PAD, TOP + listH);
            int y = TOP - (int) scroll;
            for (Seen s : list) {
                if (y + CARD >= TOP && y <= TOP + listH) renderCard(g, s, y, theme0);
                y += CARD + GAP;
            }
            g.disableScissor();
 
            super.render(g, mouseX, mouseY, delta);
 
            if (list.isEmpty()) {
                g.drawCenteredString(font, goneTab ? "Nikt jeszcze nie zniknął" : "Nikogo w pobliżu",
                        width / 2, TOP + 10, 0xFFAAAAAA);
            }
        }
 
        private void renderCard(GuiGraphics g, Seen s, int y, int accent) {
            String label = s.name();
            if (goneTab) label += "  §7(" + (System.currentTimeMillis() - s.time()) / 1000 + " s temu)";
            g.drawString(font, s.name(), left + PAD + 6, y + 6, accent);
            if (goneTab) {
                g.drawString(font, (System.currentTimeMillis() - s.time()) / 1000 + " s temu",
                        left + PAD + 6, y + 18, 0xFFAAAAAA);
            }
 
            int x = left + PAD + 6;
            int iy = y + (goneTab ? 32 : 24);
            for (int j = 0; j < SLOTS.length; j++) {
                ItemStack stack = s.gear()[j];
                if (stack.isEmpty()) continue;
                g.renderItem(stack, x, iy);
                g.drawString(font, enchant(stack), x + 1, iy + 17, 0xFFFFFF55, false);
                x += 19;
            }
            ItemStack hand = s.gear()[4];
            if (hand.getItem() instanceof SwordItem && hand.isDamageableItem()) {
                int percent = 100 * (hand.getMaxDamage() - hand.getDamageValue()) / hand.getMaxDamage();
                int col = percent > 50 ? 0xFF55FF55 : percent > 20 ? 0xFFFFAA00 : 0xFFFF5555;
                g.drawString(font, percent + "%", x + 4, iy + 5, col);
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
        public boolean isPauseScreen() { return false; }
    }
}
 
