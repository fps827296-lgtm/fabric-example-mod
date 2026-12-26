
package pl.grinchradar;
 
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
 
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
 
public class GrinchRadarClient implements ClientModInitializer {
    static boolean enabled = false;
    static final double RANGE = 100.0;
    static final Set<UUID> tagged = new HashSet<>();
    private static Object lastLevel;
 
    // 10 kolorów do wyboru - {r, g, b} w zakresie 0..1
    static final float[][] COLORS = {
            {1f, 0.1f, 0.1f},   // czerwony
            {1f, 0.55f, 0f},    // pomarańcz
            {1f, 0.9f, 0f},     // żółty
            {0.2f, 1f, 0.2f},   // zielony
            {0f, 1f, 0.8f},     // turkusowy
            {0.2f, 0.6f, 1f},   // niebieski
            {0.6f, 0.2f, 1f},   // fioletowy
            {1f, 0.2f, 0.8f},   // różowy
            {1f, 1f, 1f},       // biały
            {0.6f, 0.6f, 0.6f}, // szary
    };
    static int colorIndex = 0;
 
    @Override
    public void onInitializeClient() {
        load();
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Otwórz Grinch Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "Grinch Radar"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != lastLevel) {
                lastLevel = client.level;
                tagged.clear();
            }
            while (key.consumeClick()) {
                if (client.player != null) client.setScreen(new GrinchScreen());
            }
            if (enabled && client.level != null && client.player != null) {
                for (Player p : client.level.players()) {
                    if (p == client.player) continue;
                    if (tagged.contains(p.getUUID())) continue;
                    if (p.distanceTo(client.player) <= RANGE && holdsGrinchAxe(p)) {
                        tagged.add(p.getUUID());
                    }
                }
            }
        });
 
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            if (!enabled || tagged.isEmpty()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
 
            PoseStack matrices = context.matrixStack();
            Vec3 cam = context.camera().getPosition();
            float[] col = COLORS[colorIndex];
 
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.disableDepthTest(); // żeby było widać przez ściany
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.lineWidth(2.5f);
 
            Tesselator tess = Tesselator.getInstance();
            BufferBuilder buf = tess.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f m = matrices.last().pose();
            boolean any = false;
 
            for (Player p : mc.level.players()) {
                if (p == mc.player) continue;
                if (!tagged.contains(p.getUUID())) continue;
                AABB box = p.getBoundingBox().inflate(0.05).move(-cam.x, -cam.y, -cam.z);
                addBox(buf, m, box, col[0], col[1], col[2]);
                any = true;
            }
 
            if (any) BufferUploader.drawWithShader(buf.buildOrThrow());
 
            RenderSystem.lineWidth(1f);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
        });
    }
 
    static void addBox(BufferBuilder buf, Matrix4f m, AABB box, float r, float g, float b) {
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;
        float[][] pts = {
                {x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}, {x1, y1, z2},
                {x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}
        };
        int[][] edges = {
                {0,1},{1,2},{2,3},{3,0},
                {4,5},{5,6},{6,7},{7,4},
                {0,4},{1,5},{2,6},{3,7}
        };
        for (int[] e : edges) {
            float[] p1 = pts[e[0]], p2 = pts[e[1]];
            buf.addVertex(m, p1[0], p1[1], p1[2]).setColor(r, g, b, 1f);
            buf.addVertex(m, p2[0], p2[1], p2[2]).setColor(r, g, b, 1f);
        }
    }
 
    static boolean holdsGrinchAxe(Player p) {
        return isGrinchAxe(p.getMainHandItem()) || isGrinchAxe(p.getOffhandItem());
    }
 
    static boolean isGrinchAxe(ItemStack stack) {
        return stack.is(Items.GOLDEN_AXE);
    }
 
    static Path config() {
        return FabricLoader.getInstance().getConfigDir().resolve("grinchradar.txt");
    }
 
    static void load() {
        try {
            String[] s = Files.readString(config()).trim().split(",");
            enabled = Boolean.parseBoolean(s[0]);
            colorIndex = Math.floorMod(Integer.parseInt(s[1]), COLORS.length);
        } catch (Exception ignored) { }
    }
 
    static void save() {
        try { Files.writeString(config(), enabled + "," + colorIndex); } catch (Exception ignored) { }
    }
 
    static class Flat extends AbstractButton {
        private final Runnable action;
        private final boolean selected;
        private final int fillColor;
 
        Flat(String label, int x, int y, int w, int h, boolean selected, int fillColor, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.action = action;
            this.selected = selected;
            this.fillColor = fillColor;
        }
 
        @Override
        public void onPress() { action.run(); }
 
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(getX(), getY(), getX() + width, getY() + height, fillColor);
            g.renderOutline(getX(), getY(), width, height, selected ? 0xFFFFFFFF : 0xFF444444);
            if (!getMessage().getString().isEmpty()) {
                g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                        getX() + width / 2, getY() + (height - 8) / 2, 0xFFFFFFFF);
            }
        }
 
        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
    }
 
    static class GrinchScreen extends Screen {
        private static final int W = 240;
        private int left;
 
        GrinchScreen() { super(Component.literal("Grinch Radar")); }
 
        @Override
        protected void init() {
            left = width / 2 - W / 2;
            int accent = toArgb(COLORS[colorIndex]);
 
            addRenderableWidget(new Flat(enabled ? "WŁĄCZONY" : "WYŁĄCZONY", left + 10, 34, W - 20, 20,
                    false, enabled ? 0xFF2E7D32 : 0xFF7D2E2E, () -> {
                enabled = !enabled;
                save();
                rebuildWidgets();
            }));
 
            int size = 36, gap = 4, perRow = 5;
            int startX = left + (W - (size * perRow + gap * (perRow - 1))) / 2;
            for (int i = 0; i < COLORS.length; i++) {
                int row = i / perRow, col = i % perRow;
                int x = startX + col * (size + gap);
                int y = 66 + row * (size + gap);
                int idx = i;
                addRenderableWidget(new Flat("", x, y, size, size, i == colorIndex, toArgb(COLORS[i]), () -> {
                    colorIndex = idx;
                    save();
                    rebuildWidgets();
                }));
            }
        }
 
        private int toArgb(float[] c) {
            return 0xFF000000 | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
        }
 
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int h = 66 + 2 * (36 + 4) + 10;
            g.fill(left, 10, left + W, 10 + h, 0xE8181818);
            g.renderOutline(left, 10, W, h, 0xFFFFAA00);
        }
 
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            g.drawCenteredString(font, title, width / 2, 16, 0xFFFFAA00);
        }
 
        @Override
        public boolean isPauseScreen() { return false; }
    }
}
 
