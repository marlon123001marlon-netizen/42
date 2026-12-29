package de.mxrlon.gui;

import de.mxrlon.Config;
import de.mxrlon.WorldFx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public class EffectScreen extends BaseScreen {
    private final boolean kill;

    public EffectScreen(Screen parent, boolean kill) {
        super(kill ? "Kill Effects" : "Mace Effects", parent);
        this.kill = kill;
        large(Icon.item(kill ? Items.NETHERITE_SWORD : Items.MACE),
                kill ? "Wenn du jemanden tötest" : "Wenn du mit der Mace triffst");
    }

    @Override
    protected void init() {
        super.init();
        Config.Fx fx = kill ? Config.data.killFx : Config.data.maceFx;
        toggle(kill ? "Kill Effects" : "Mace Effects", () -> fx.on, () -> fx.on = !fx.on);
        var types = kill ? WorldFx.KILL_TYPES : WorldFx.MACE_TYPES;
        Item[] icons = kill ? new Item[]{Items.LIGHTNING_ROD, Items.GLOWSTONE_DUST, Items.FIREWORK_ROCKET,
                Items.SOUL_LANTERN, Items.ENDER_PEARL, Items.AMETHYST_SHARD, Items.NETHER_STAR, Items.CAKE,
                Items.POPPY, Items.IRON_CHAIN} : new Item[]{Items.WIND_CHARGE, Items.COBBLESTONE, Items.END_ROD,
                Items.POINTED_DRIPSTONE, Items.GRAVEL, Items.GLASS, Items.FIRE_CHARGE, Items.FEATHER,
                Items.ENCHANTED_BOOK};
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            addRenderableWidget(new FlatButton(left + 10 + (i % 3) * 142, top + 42 + (i / 3) * 25, 138, 22,
                    () -> type + ": " + (fx.types.contains(type) ? "an" : "aus"), () -> {
                if (!fx.types.remove(type)) fx.types.add(type);
            }).icon(Icon.item(icons[i])));
        }
        colorPicker(left + 18, top + 164, () -> fx.color, v -> fx.color = v);
        addRenderableWidget(new Slider(left + 230, top + 148, 190, "Größe", 0.3f, 3f,
                () -> fx.size, v -> fx.size = v));
        addRenderableWidget(new Slider(left + 230, top + 180, 190, "Dauer", 0.3f, 3f,
                () -> fx.time, v -> fx.time = v));
        addRenderableWidget(new FlatButton(left + 230, top + 214, 190, 24, () -> "Im Spiel testen", () -> {
            minecraft.setScreen(null);
            WorldFx.preview(fx);
        }).icon(Icon.item(Items.SPYGLASS)));
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, Ui.text("Farbe"), left + 18, top + 151, GRAY);
    }
}
