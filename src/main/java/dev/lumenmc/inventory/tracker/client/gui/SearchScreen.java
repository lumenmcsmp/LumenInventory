package dev.lumenmc.inventory.tracker.client.gui;

import dev.lumenmc.inventory.tracker.client.ClientConfig;
import dev.lumenmc.inventory.tracker.client.Highlights;
import dev.lumenmc.inventory.tracker.client.Tracker;
import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import dev.lumenmc.inventory.tracker.logic.Finder;
import dev.lumenmc.inventory.tracker.logic.Finder.Hit;
import dev.lumenmc.ui.feedback.Toasts;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Item search over every remembered container: a LumenUI list with dimension, distance and source filters and a highlight button. */
public final class SearchScreen {
    private static final int[] DISTANCES = {16, 32, 64, 128, 256, 512};
    private static final int HIGHLIGHT_SHOWN_MAX = 30;
    private static final Map<String, ItemStack> ICONS = new HashMap<>();
    private static boolean panelErrorShown;

    private SearchScreen() {}

    private static Component t(String key, Object... args) { return Component.translatable("lumenchesttracker." + key, args); }

    private static ItemStack stack(String id) {
        return ICONS.computeIfAbsent(id, k -> {
            Identifier ident = Identifier.tryParse(k);
            Item item = ident == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(ident);
            return new ItemStack(item);
        });
    }

    private static String nameOf(String id) {
        ItemStack s = stack(id);
        return s.isEmpty() ? id : s.getHoverName().getString();
    }

    private static String dimLabel(String dim) {
        return switch (dim) {
            case "minecraft:overworld" -> t("dim.overworld").getString();
            case "minecraft:the_nether" -> t("dim.nether").getString();
            case "minecraft:the_end" -> t("dim.end").getString();
            default -> Finder.shortDim(dim);
        };
    }

    private static String here() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? "" : mc.level.dimension().identifier().toString();
    }

    private static double[] me() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? new double[3] : new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()};
    }

    public static Screen create(Screen parent) {
        AtomicReference<ListScreen<Hit>> self = new AtomicReference<>();
        ClientConfig cfg = ClientConfig.get();
        double[] p = me();
        String dim = here();

        ListScreen.Builder<Hit> b = ListScreen.builder(t("title"),
                () -> Finder.flatten(Tracker.all(), SearchScreen::nameOf), Hit::id, Hit::searchText);
        b.title(h -> Component.literal(h.name() + "  x" + h.count()))
                .subtitle(SearchScreen::subtitle)
                .icon(h -> stack(h.itemId()))
                .rowHeight(22)
                .emptyText(t("empty"))
                .sort(t("sort.nearest"), Finder.nearest(dim, p[0], p[1], p[2]))
                .sort(t("sort.most"), Finder.mostItems())
                .sort(t("sort.newest"), Finder.newest())
                .filter(t("filter.dimension"), SearchScreen::dimensionChoices)
                .filter(t("filter.distance"), () -> distanceChoices(dim, p))
                .onActivate(h -> {
                    highlight(h);
                    Minecraft.getInstance().setScreenAndShow(null);
                })
                .action(new ListView.RowAction<>(h -> t("row.show"), 44, h -> true, SearchScreen::highlight))
                .action(new ListView.RowAction<>(h -> t("row.forget"), 50, h -> !h.rec().panel, h -> {
                    Tracker.forget(h.rec());
                    Highlights.clear();
                    if (self.get() != null) self.get().refresh();
                }))
                .extra(t("extra.show_all"), () -> {
                    ListScreen<Hit> s = self.get();
                    if (s == null) return;
                    List<Hit> shown = s.shownItems();
                    Set<String> seen = new LinkedHashSet<>();
                    int n = 0;
                    for (Hit h : shown) {
                        if (n >= HIGHLIGHT_SHOWN_MAX) break;
                        if (seen.add(h.rec().key())) {
                            Highlights.add(h.rec(), label(h));
                            n++;
                        }
                    }
                    Toasts.info(t("title"), t("toast.shown", n));
                })
                .extra(t("extra.clear"), Highlights::clear)
                .extra(t("extra.options"), () -> Minecraft.getInstance().setScreenAndShow(OptionsScreen.create(self.get())))
                .extrasPerRow(3);
        if (cfg.panelEnabled) b.filter(t("filter.source"), SearchScreen::sourceChoices);

        ListScreen<Hit> screen = b.build(parent);
        self.set(screen);
        if (cfg.panelEnabled) {
            Tracker.refreshPanel(() -> {
                if (Minecraft.getInstance().gui.screen() == screen) screen.refresh();
                String err = Tracker.panelError();
                if (!err.isEmpty() && !panelErrorShown) {
                    panelErrorShown = true;
                    Toasts.warn(t("title"), t("toast.panel_error", err));
                } else if (err.isEmpty()) {
                    panelErrorShown = false;
                }
            });
        }
        return screen;
    }

    private static String label(Hit h) { return h.name() + "  x" + h.count(); }

    private static void highlight(Hit h) {
        Highlights.add(h.rec(), label(h));
        ContainerRecord r = h.rec();
        Toasts.success(t("title"), t("toast.show", h.name(), r.x + " " + r.y + " " + r.z));
    }

    private static Component subtitle(Hit h) {
        ContainerRecord r = h.rec();
        double[] p = me();
        double d = Finder.distance(r, here(), p[0], p[1], p[2]);
        String where = dimLabel(r.dim) + "  " + r.x + " " + r.y + " " + r.z + (r.dbl ? " +" : "");
        String far = Double.isInfinite(d) ? "" : "  -  " + Math.round(d) + " m";
        String kind = r.panel ? t("kind.panel").getString() + (r.label.isEmpty() ? "" : " " + r.label) : t("kind." + r.kind).getString();
        String assigned = r.panel ? "" : dev.lumenmc.inventory.stash.client.AssignClient.nameAt(r.dim, r.x, r.y, r.z);
        return Component.literal((assigned.isEmpty() ? "" : "[" + assigned + "]  ") + where + far + "  -  " + kind + "  -  " + age(r));
    }

    private static String age(ContainerRecord r) {
        if (r.panel) return "";
        Finder.Age a = Finder.age(System.currentTimeMillis() - r.time);
        return switch (a.unit()) {
            case NOW -> t("age.now").getString();
            case MINUTES -> t("age.minutes", a.n()).getString();
            case HOURS -> t("age.hours", a.n()).getString();
            case DAYS -> t("age.days", a.n()).getString();
        };
    }

    private static List<ListScreen.FilterChoice<Hit>> dimensionChoices() {
        List<ListScreen.FilterChoice<Hit>> out = new ArrayList<>();
        out.add(new ListScreen.FilterChoice<>(t("filter.all"), h -> true));
        String here = here();
        if (!here.isEmpty()) out.add(new ListScreen.FilterChoice<>(t("filter.this_dim"), Finder.inDimension(here)));
        Set<String> dims = new LinkedHashSet<>();
        for (ContainerRecord r : Tracker.all()) dims.add(r.dim);
        for (String d : dims) out.add(new ListScreen.FilterChoice<>(Component.literal(dimLabel(d)), Finder.inDimension(d)));
        return out;
    }

    private static List<ListScreen.FilterChoice<Hit>> distanceChoices(String dim, double[] p) {
        List<ListScreen.FilterChoice<Hit>> out = new ArrayList<>();
        out.add(new ListScreen.FilterChoice<>(t("filter.any"), h -> true));
        for (int d : DISTANCES) out.add(new ListScreen.FilterChoice<>(t("filter.within", d), Finder.within(d, dim, p[0], p[1], p[2])));
        return out;
    }

    private static List<ListScreen.FilterChoice<Hit>> sourceChoices() {
        return List.of(new ListScreen.FilterChoice<>(t("filter.all"), h -> true),
                new ListScreen.FilterChoice<>(t("filter.mine"), Finder.fromPanel(false)),
                new ListScreen.FilterChoice<>(t("filter.panel"), Finder.fromPanel(true)));
    }
}
