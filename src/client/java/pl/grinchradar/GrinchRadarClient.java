package pl.grinchradar;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class GrinchRadarClient implements ClientModInitializer {
    static boolean enabled = false;
    // Nazwa przedmiotu do dopasowania. Zmień tutaj, jeśli event ma inną pisownię.
    static final String TARGET_NAME = "Siekiera Grincha";

    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Włącz/wyłącz Grinch Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "Grinch Radar"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "Grinch Radar: " + (enabled ? "§aWŁĄCZONY" : "§cWYŁĄCZONY")), true);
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
                if (!holdsGrinchAxe(p)) continue;

                double x1 = p.getBoundingBox().minX - cam.x;
                double y1 = p.getBoundingBox().minY - cam.y;
                double z1 = p.getBoundingBox().minZ - cam.z;
                double x2 = p.getBoundingBox().maxX - cam.x;
                double y2 = p.getBoundingBox().maxY - cam.y;
                double z2 = p.getBoundingBox().maxZ - cam.z;

                matrices.pushPose();
                var consumer = bufferSource.getBuffer(RenderType.lines());
                LevelRenderer.renderLineBox(matrices, consumer, x1, y1, z1, x2, y2, z2,
                        1.0f, 0.1f, 0.1f, 1.0f, 0.1f, 0.1f, 1.0f);
                matrices.popPose();
            }
            bufferSource.endBatch(RenderType.lines());
        });
    }

    static boolean holdsGrinchAxe(Player p) {
        ItemStack main = p.getMainHandItem();
        ItemStack off = p.getOffhandItem();
        return isGrinchAxe(main) || isGrinchAxe(off);
    }

    static boolean isGrinchAxe(ItemStack stack) {
        // Podświetla każdą złotą siekierę tego typu - nazwaną "Siekiera Grincha"
        // albo bez nazwy (ta sama tekstura/model, np. po wyczyszczeniu nazwy w kowadle).
        return stack.is(Items.GOLDEN_AXE);
    }
}
