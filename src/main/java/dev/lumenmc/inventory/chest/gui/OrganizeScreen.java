package dev.lumenmc.inventory.chest.gui;

import dev.lumenmc.inventory.chest.ChestClient;
import dev.lumenmc.inventory.chest.data.ClientConfig;
import dev.lumenmc.inventory.chest.data.Lang;
import dev.lumenmc.inventory.chest.filter.FilterCheck;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.net.CancelPayload;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import dev.lumenmc.inventory.chest.net.RequestPayload;
import dev.lumenmc.ui.layout.UiLayout;
import dev.lumenmc.ui.logic.SliderMapping;
import dev.lumenmc.ui.screen.LumenScreen;
import dev.lumenmc.ui.theme.Palette;
import dev.lumenmc.ui.widget.Dropdown;
import dev.lumenmc.ui.widget.Slider;
import dev.lumenmc.ui.widget.Widgets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Panel opened from the inventory button: mode, radius, spill, item filters, start and stop. Filters are checked as you
 * type, and the status line shows the problem, the live progress, or that it is ready.
 */
public class OrganizeScreen extends LumenScreen {
    private static final int LABEL_H = 11;

    private EditBox includeBox;
    private EditBox excludeBox;
    private Button startButton;
    private Button stopButton;
    private List<FilterCheck.Problem> includeProblems = List.of();
    private List<FilterCheck.Problem> excludeProblems = List.of();

    // y positions computed in init() so rendering and widgets always agree
    private int whatLabelY;
    private int filtersLabelY;
    private int includeLabelY;
    private int excludeLabelY;
    private int statusY;

    public OrganizeScreen(Screen parent) {
        super(Lang.t("panel.title"), parent);
    }

    @Override
    protected void init() {
        ClientConfig c = ClientConfig.get();
        UiLayout layout = layout();
        int row = layout.row();
        int left = layout.left();
        int right = layout.rightX();
        int half = layout.halfWidth();
        int full = layout.width();

        int y = TITLE_Y + font.lineHeight + 10;
        whatLabelY = y;
        y += LABEL_H;

        List<Dropdown.Option<GroupMode>> modes = new ArrayList<>();
        for (GroupMode m : GroupMode.values()) modes.add(new Dropdown.Option<>(modeName(m), m));
        Button mode = Dropdown.button(this, left, y, half, 20, Component.literal(Lang.s("panel.mode") + ": "), modes, c.mode, v -> {
            c.mode = v;
            ClientConfig.save();
        });
        mode.setTooltip(Tooltip.create(Lang.t("panel.mode_tip")));
        this.addRenderableWidget(mode);

        Slider radius = new Slider(right, y, half, Lang.t("panel.radius"), SliderMapping.linear(1, 48, 1), c.radius,
                v -> Lang.t("panel.blocks", (int) v), v -> c.radius = (int) v);
        radius.setTooltip(Tooltip.create(Lang.t("panel.radius_tip")));
        this.addRenderableWidget(radius);
        y += row;

        this.addRenderableWidget(Widgets.toggle(left, y, half, Lang.t("panel.spill"), Lang.t("panel.spill_tip"),
                () -> c.mixOverflow, v -> c.mixOverflow = v));
        this.addRenderableWidget(Widgets.plain(right, y, half, Lang.t("panel.options"), Lang.t("panel.options_tip"), b -> {
            saveText();
            this.minecraft.setScreenAndShow(OptionsScreen.create(this));
        }));
        y += row + 4;

        filtersLabelY = y;
        y += LABEL_H;
        includeLabelY = y;
        y += LABEL_H;
        includeBox = filterBox(left, y, full, "panel.include", "panel.include_tip", "minecraft:stone, #minecraft:logs",
                c.include, p -> includeProblems = p);
        y += row + 2;
        excludeLabelY = y;
        y += LABEL_H;
        excludeBox = filterBox(left, y, full, "panel.exclude", "panel.exclude_tip", "minecraft:diamond, #minecraft:ores",
                c.exclude, p -> excludeProblems = p);
        y += row + 4;

        statusY = y;
        y += 14;

        startButton = this.addRenderableWidget(Widgets.plain(left, y, half, Lang.t("panel.start"), Lang.t("panel.start_tip"), b -> {
            saveText();
            ChestClient.sendRequest();
            onClose();
        }));
        stopButton = this.addRenderableWidget(Widgets.plain(right, y, half, Lang.t("panel.stop"), Lang.t("panel.stop_tip"), b -> {
            if (ClientPlayNetworking.canSend(CancelPayload.TYPE)) ClientPlayNetworking.send(new CancelPayload());
        }));
        y += row;
        this.addRenderableWidget(Widgets.plain(left, y, full, Lang.t("gui.done"), null, b -> onClose()));
    }

    private EditBox filterBox(int x, int y, int w, String labelKey, String tipKey, String hint, String value,
                              java.util.function.Consumer<List<FilterCheck.Problem>> problems) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Lang.t(labelKey));
        box.setMaxLength(500);
        box.setHint(Component.literal(hint));
        box.setTooltip(Tooltip.create(Lang.t(tipKey)));
        box.setResponder(text -> {
            List<FilterCheck.Problem> found = FilterCheck.check(text, OrganizeScreen::itemExists);
            problems.accept(found);
            box.setTextColor(found.isEmpty() ? 0xFFE0E0E0 : palette().negative());
        });
        box.setValue(value); // fires the responder, which sets the problems and the color for the saved text
        return this.addRenderableWidget(box);
    }

    private static boolean itemExists(String id) {
        Identifier parsed = Identifier.tryParse(id);
        return parsed != null && BuiltInRegistries.ITEM.containsKey(parsed);
    }

    private void saveText() {
        ClientConfig c = ClientConfig.get();
        c.include = this.includeBox.getValue();
        c.exclude = this.excludeBox.getValue();
        ClientConfig.save();
    }

    private static Component modeName(GroupMode m) {
        return Lang.t("mode." + m.name().toLowerCase());
    }

    private boolean serverHasMod() {
        return ClientPlayNetworking.canSend(RequestPayload.TYPE);
    }

    private boolean running() {
        ProgressPayload p = ChestClient.lastProgress;
        return p != null && p.state() < ProgressPayload.DONE;
    }

    /** Text and color of the status line, by priority: no server, bad filter, run in progress, ready. */
    private Component status(int[] color) {
        Palette p0 = palette();
        color[0] = p0.negative();
        if (!serverHasMod()) return Lang.t("panel.no_server");
        color[0] = p0.warning();
        FilterCheck.Problem p = !includeProblems.isEmpty() ? includeProblems.get(0)
                : !excludeProblems.isEmpty() ? excludeProblems.get(0) : null;
        if (p != null) return Lang.t("panel.filter_problem", p.entry(), Lang.s("panel.problem_" + p.reason()));
        color[0] = p0.textMuted();
        if (running()) {
            ProgressPayload prog = ChestClient.lastProgress;
            return Lang.t("panel.running", prog.itemsMoved(), prog.containersLeft());
        }
        return Lang.t("panel.ready");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean ok = serverHasMod() && includeProblems.isEmpty() && excludeProblems.isEmpty();
        startButton.active = ok && !running();
        stopButton.active = serverHasMod() && running();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int left = layout().left();
        Palette p = palette();
        graphics.text(this.font, Lang.t("panel.section_what"), left, whatLabelY, p.textMuted());
        graphics.text(this.font, Lang.t("panel.section_filters"), left, filtersLabelY, p.textMuted());
        graphics.text(this.font, Lang.t("panel.include"), left, includeLabelY, p.text());
        graphics.text(this.font, Lang.t("panel.exclude"), left, excludeLabelY, p.text());
        int[] color = new int[1];
        graphics.text(this.font, status(color), left, statusY, color[0]);
    }

    @Override
    protected void onLeave() {
        saveText();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
