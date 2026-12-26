
package pl.grinchradar;
 
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
 
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
 
public class GrinchRadarClient implements ClientModInitializer {
    static boolean enabled = false;
    // Nazwa przedmiotu (informacyjnie - nie jest już wymagana do podświetlenia).
    static final String TARGET_NAME = "Siekiera Grincha";
    static final double RANGE = 100.0; // zasięg wykrycia w blokach
 
    // Gracze raz zauważeni z siekierą - zostają oznaczeni na stałe, dopóki nie zmienisz świata.
    static final Set<UUID> tagged = new HashSet<>();
    private static Object lastLevel;
 
    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Włącz/wyłącz Grinch Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "Grinch Radar"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != lastLevel) {
                lastLevel = client.level;
                tagged.clear();
            }
            while (key.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "Grinch Radar: " + (enabled ? "§aWŁĄCZONY" : "§cWYŁĄCZONY")), true);
                }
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
            if (!enabled) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
 
            PoseStack matrices = context.matrixStack();
            MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
            Vec3 cam = context.camera().getPosition();
 
            for (Player p : mc.level.players()) {
                if (p == mc.player) continue;
                if (!tagged.contains(p.getUUID())) continue;
 
                AABB box = p.getBoundingBox().inflate(0.05).move(-cam.x, -cam.y, -cam.z);
                VertexConsumer consumer = bufferSource.getBuffer(RenderType.lines());
                drawBox(matrices, consumer, box, 1f, 0.1f, 0.1f, 1f);
            }
            bufferSource.endBatch(RenderType.lines());
        });
    }
 
    // Rysuje 12 krawędzi prostokątnego pudełka jako linie.
    static void drawBox(PoseStack matrices, VertexConsumer consumer, AABB box, float r, float g, float b, float a) {
        Matrix4f m = matrices.last().pose();
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;
 
        float[][] pts = {
                {x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}, {x1, y1, z2}, // dół
                {x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}  // góra
        };
        int[][] edges = {
                {0,1},{1,2},{2,3},{3,0}, // dolny kwadrat
                {4,5},{5,6},{6,7},{7,4}, // górny kwadrat
                {0,4},{1,5},{2,6},{3,7}  // słupki
        };
        for (int[] e : edges) {
            float[] p1 = pts[e[0]], p2 = pts[e[1]];
            float nx = p2[0]-p1[0], ny = p2[1]-p1[1], nz = p2[2]-p1[2];
            consumer.addVertex(m, p1[0], p1[1], p1[2]).setColor(r, g, b, a).setNormal(nx, ny, nz);
            consumer.addVertex(m, p2[0], p2[1], p2[2]).setColor(r, g, b, a).setNormal(nx, ny, nz);
        }
    }
 
    static boolean holdsGrinchAxe(Player p) {
        return isGrinchAxe(p.getMainHandItem()) || isGrinchAxe(p.getOffhandItem());
    }
 
    static boolean isGrinchAxe(ItemStack stack) {
        // Podświetla każdą złotą siekierę - nazwaną "Siekiera Grincha" albo bez nazwy.
        return stack.is(Items.GOLDEN_AXE);
    }
}
 
