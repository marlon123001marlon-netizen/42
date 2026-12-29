package de.mxrlon.gui;

import de.mxrlon.Config;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainScreen extends BaseScreen {
    private final List<FlatButton> cards = new ArrayList<>();
    private String query = "";
    private static int page = 0;

    public MainScreen() {
        super("7 Mxrlon", null);
        ownTitle = true;
    }

    private void card(Icon icon, String name, Runnable action) {
        cards.add(addRenderableWidget(new FlatButton(0, 0, 86, 52, () -> name, action).icon(icon)));
    }

    private void layout() {
        int n = 0;
        for (FlatButton card : cards) {
            // Ohne Suche zeigt jede Seite 8 Karten, die Suche findet alle
            card.visible = query.isEmpty() ? cards.indexOf(card) / 8 == page
                    : card.text().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
            if (!card.visible) continue;
            card.setPosition(left + 9 + (n % 4) * 92, top + 58 + (n / 4) * 56);
            n++;
        }
    }

    @Override
    protected void init() {
        super.init();
        cards.clear();
        EditBox search = new EditBox(font, left + 14, top + 35, W - 28, 16, Ui.text("Suche"));
        search.setHint(Ui.text("Suche"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            layout();
        });
        addRenderableWidget(search);
        card(Icon.LOCK, "Drop-Schutz", () -> minecraft.setScreen(new ProtectionScreen(this)));
        card(Icon.LOOT, "Dropped Loot", () -> minecraft.setScreen(new LootScreen(this)));
        card(Icon.HAND, "Hand-Items",
                () -> minecraft.setScreen(new ItemScaleScreen(this, true)));
        card(Icon.GROUND, "Boden-Items",
                () -> minecraft.setScreen(new ItemScaleScreen(this, false)));
        card(Icon.item(Items.CHEST), "Inventory Save", () -> minecraft.setScreen(new KitScreen(this)));
        card(Icon.item(Items.SPYGLASS), "InvSee",
                () -> minecraft.setScreen(new ItemListScreen(this, ItemListScreen.Mode.SUMMARY)));
        card(Icon.item(Items.TOTEM_OF_UNDYING), "Totem Pop", () -> minecraft.setScreen(new TotemScreen(this)));
        card(Icon.item(Items.JUKEBOX), "Sounds", () -> minecraft.setScreen(new SoundScreen(this)));
        card(Icon.item(Items.WRITABLE_BOOK), "Auto-Text", () -> minecraft.setScreen(new AutoTextScreen(this)));
        card(Icon.item(Items.ARMOR_STAND), "Hitboxes", () -> minecraft.setScreen(new HitboxScreen(this)));
        card(Icon.item(Items.NETHERITE_SWORD), "Kill Effects",
                () -> minecraft.setScreen(new EffectScreen(this, true)));
        card(Icon.item(Items.MACE), "Mace Effects", () -> minecraft.setScreen(new EffectScreen(this, false)));
        addRenderableWidget(new FlatButton(left + 195, top + 184, 84, 22, () -> "Seite " + (page + 1) + "/2", () -> {
            page = 1 - page;
            layout();
        }));
        addRenderableWidget(new FlatButton(left + 9, top + 184, 182, 22,
                () -> "Mod Enable  ·  " + (Config.data.enabled ? "ON" : "OFF"),
                () -> Config.data.enabled = !Config.data.enabled));
        addRenderableWidget(new FlatButton(left + 285, top + 184, 86, 22, () -> "Design",
                () -> minecraft.setScreen(new ThemeScreen(this))));
        layout();
    }

    @Override
    protected void renderContent(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY) {
        String text = "7 Mxrlon";
        int accent = Theme.current().accent();
        long now = net.minecraft.util.Util.getMillis();
        int width = 0;
        for (int i = 0; i < text.length(); i++) width += font.width(Ui.title(String.valueOf(text.charAt(i))));
        int x = left + (W - width) / 2;
        for (int i = 0; i < text.length(); i++) {
            var letter = Ui.title(String.valueOf(text.charAt(i)));
            float wave = (float) Math.sin(now / 260.0 - i * 0.6);
            float shine = (float) (0.5 + 0.5 * Math.sin(now / 420.0 - i * 0.45));
            g.pose().pushMatrix();
            g.pose().translate(x, top + 13 + wave * 2.5f);
            g.drawString(font, letter, 0, 0, net.minecraft.util.ARGB.srgbLerp(shine, accent, 0xFFFFFFFF) | 0xFF000000);
            g.pose().popMatrix();
            x += font.width(letter);
        }
    }
}
