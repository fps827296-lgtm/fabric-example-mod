
package pl.netherlist;
 
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
 
import java.util.List;
 
public class NetherListClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Otwórz Ana Radar", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "Ana Radar"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null) client.setScreen(new ListScreen(0));
            }
        });
    }
 
    static boolean fullNetherite(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(Items.NETHERITE_HELMET)
                && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE)
                && p.getItemBySlot(EquipmentSlot.LEGS).is(Items.NETHERITE_LEGGINGS)
                && p.getItemBySlot(EquipmentSlot.FEET).is(Items.NETHERITE_BOOTS);
    }
 
    static class ListScreen extends Screen {
        private static final int PER_PAGE = 7;
        private int page;
        private List<String> names = List.of();
 
        ListScreen(int page) {
            super(Component.literal("Ana Radar"));
            this.page = page;
        }
 
        @Override
        protected void init() {
            names = minecraft.level.players().stream()
                    .filter(p -> p != minecraft.player && fullNetherite(p))
                    .map(p -> p.getGameProfile().getName())
                    .sorted()
                    .toList();
 
            int pages = Math.max(1, (names.size() + PER_PAGE - 1) / PER_PAGE);
            page = Math.max(0, Math.min(page, pages - 1));
 
            for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < names.size(); i++) {
                String nick = names.get(page * PER_PAGE + i);
                int y = 40 + i * 22;
                button("TPA", width / 2, y, 50, () -> command("tpa " + nick));
                button("Stats", width / 2 + 55, y, 50, () -> command("stats " + nick));
            }
 
            int bottom = 40 + PER_PAGE * 22 + 5;
            button("<", width / 2 - 105, bottom, 30, () -> minecraft.setScreen(new ListScreen(page - 1)));
            button("Odśwież", width / 2 - 35, bottom, 70, () -> minecraft.setScreen(new ListScreen(page)));
            button(">", width / 2 + 75, bottom, 30, () -> minecraft.setScreen(new ListScreen(page + 1)));
        }
 
        private void button(String label, int x, int y, int w, Runnable action) {
            addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                    .bounds(x, y, w, 20).build());
        }
 
        private void command(String cmd) {
            Minecraft mc = minecraft;
            mc.setScreen(null); // zamykamy, żeby było widać odpowiedź serwera
            mc.player.connection.sendCommand(cmd);
        }
 
        @Override
        public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredString(font, title, width / 2, 20, 0xFFFFFFFF);
            for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < names.size(); i++) {
                context.drawString(font, names.get(page * PER_PAGE + i),
                        width / 2 - 105, 46 + i * 22, 0xFFFFFFFF);
            }
            if (names.isEmpty()) {
                context.drawCenteredString(font, "Nikogo w pobliżu", width / 2, 50, 0xFFAAAAAA);
            }
        }
 
        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
 
