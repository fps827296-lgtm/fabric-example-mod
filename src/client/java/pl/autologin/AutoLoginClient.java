
package pl.autologin;
 
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
 
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
 
public class AutoLoginClient implements ClientModInitializer {
    record Profile(String name, String command) {}
 
    static final List<Profile> profiles = new ArrayList<>();
    static final int ACCENT = 0xFFFFAA00;
 
    @Override
    public void onInitializeClient() {
        load();
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Otwórz AutoLogin", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "AutoLogin"));
 
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null) client.setScreen(new ListScreen());
            }
        });
    }
 
    static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("autologin.txt");
    }
 
    // Format pliku: nazwa|||komenda, jedna linijka na serwer.
    // Hasło w komendzie jest zapisane jawnym tekstem w tym pliku na dysku.
    static void load() {
        profiles.clear();
        try {
            for (String line : Files.readAllLines(file())) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|\\|\\|", 2);
                if (p.length == 2) profiles.add(new Profile(p[0], p[1]));
            }
        } catch (Exception ignored) { } // brak pliku = pusta lista
    }
 
    static void save() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Profile p : profiles) sb.append(p.name()).append("|||").append(p.command()).append("\n");
            Files.writeString(file(), sb.toString());
        } catch (Exception ignored) { }
    }
 
    static class Flat extends AbstractButton {
        private final Runnable action;
 
        Flat(String label, int x, int y, int w, int h, Runnable action) {
            super(x, y, w, h, Component.literal(label));
            this.action = action;
        }
 
        @Override
        public void onPress() { action.run(); }
 
        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? 0xFF505050 : 0xFF303030);
            g.renderOutline(getX(), getY(), width, height, ACCENT);
            g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                    getX() + width / 2, getY() + (height - 8) / 2, 0xFFFFFFFF);
        }
 
        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
 
    static class ListScreen extends Screen {
        private static final int ROW = 26, W = 300;
        private int left;
 
        ListScreen() {
            super(Component.literal("AutoLogin"));
        }
 
        @Override
        protected void init() {
            left = width / 2 - W / 2;
            int y = 36;
            for (Profile p : profiles) {
                final Profile pf = p;
                add("Użyj: " + p.name(), left + 8, y, W - 70, 20, () -> use(pf));
                add("X", left + W - 54, y, 46, 20, () -> { profiles.remove(pf); save(); rebuildWidgets(); });
                y += ROW;
            }
            add("Dodaj serwer", left + 8, y + 6, W - 16, 20, () -> minecraft.setScreen(new EditScreen(null)));
        }
 
        private void add(String label, int x, int y, int w, int h, Runnable action) {
            addRenderableWidget(new Flat(label, x, y, w, h, action));
        }
 
        private void use(Profile p) {
            var player = minecraft.player;
            minecraft.setScreen(null);
            player.connection.sendCommand(p.command().startsWith("/") ? p.command().substring(1) : p.command());
        }
 
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int h = 36 + (profiles.size() + 1) * ROW + 10;
            g.fill(left, 8, left + W, 8 + h, 0xE0181818);
            g.renderOutline(left, 8, W, h, ACCENT);
        }
 
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            g.drawCenteredString(font, title, width / 2, 14, ACCENT);
            if (profiles.isEmpty()) {
                g.drawCenteredString(font, "Brak zapisanych serwerów", width / 2, 36, 0xFFAAAAAA);
            }
        }
 
        @Override
        public boolean isPauseScreen() { return false; }
    }
 
    static class EditScreen extends Screen {
        private static final int W = 300;
        private final Profile editing;
        private EditBox nameBox, cmdBox;
        private int left;
 
        EditScreen(Profile editing) {
            super(Component.literal(editing == null ? "Nowy serwer" : "Edytuj serwer"));
            this.editing = editing;
        }
 
        @Override
        protected void init() {
            left = width / 2 - W / 2;
 
            nameBox = new EditBox(font, left + 8, 40, W - 16, 20, Component.literal("Nazwa"));
            nameBox.setMaxLength(32);
            nameBox.setHint(Component.literal("np. mojserwer.pl"));
            if (editing != null) nameBox.setValue(editing.name());
            addRenderableWidget(nameBox);
 
            cmdBox = new EditBox(font, left + 8, 80, W - 16, 20, Component.literal("Komenda"));
            cmdBox.setMaxLength(128);
            cmdBox.setHint(Component.literal("/login twoje_haslo"));
            if (editing != null) cmdBox.setValue(editing.command());
            addRenderableWidget(cmdBox);
 
            addRenderableWidget(new Flat("Zapisz", left + 8, 112, W - 16, 20, this::save));
            addRenderableWidget(new Flat("Anuluj", left + 8, 140, W - 16, 20,
                    () -> minecraft.setScreen(new ListScreen())));
        }
 
        private void save() {
            String name = nameBox.getValue().trim();
            String cmd = cmdBox.getValue().trim();
            if (name.isEmpty() || cmd.isEmpty()) return;
            if (editing != null) profiles.remove(editing);
            profiles.add(new Profile(name, cmd));
            AutoLoginClient.save();
            minecraft.setScreen(new ListScreen());
        }
 
        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(left, 8, left + W, 170, 0xE0181818);
            g.renderOutline(left, 8, W, 162, ACCENT);
        }
 
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            g.drawCenteredString(font, title, width / 2, 14, ACCENT);
            g.drawString(font, "Nazwa serwera:", left + 8, 30, 0xFFAAAAAA);
            g.drawString(font, "Komenda (z hasłem):", left + 8, 70, 0xFFAAAAAA);
            g.drawString(font, "Hasło trzyma się w zwykłym pliku na dysku.", left + 8, 150, 0xFFFF5555);
        }
 
        @Override
        public boolean isPauseScreen() { return false; }
    }
}
 
