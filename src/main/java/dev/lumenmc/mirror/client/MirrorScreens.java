package dev.lumenmc.mirror.client;

import dev.lumenmc.mirror.net.MirrorEntry;
import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.SavePlacePayload;
import dev.lumenmc.mirror.net.SavePlaceResultPayload;
import dev.lumenmc.mirror.net.TeleportRequestPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import dev.lumenmc.ui.feedback.Toasts;
import dev.lumenmc.ui.screen.ListScreen;
import dev.lumenmc.ui.widget.ListView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The mirror list, built with LumenUI. Only loaded when LumenUI is present. The server decides; this only asks. */
final class MirrorScreens {
    private static final List<String> CATEGORIES = MirrorSort.CATEGORIES;
    private static long nonce = System.currentTimeMillis();
    private static boolean pending;
    private static ListScreen<MirrorEntry> current;
    private static boolean saving;

    private MirrorScreens() {}

    static void open(OpenMirrorPayload p) {
        pending = false;
        List<MirrorEntry> entries = List.copyOf(p.entries());
        ListScreen.Builder<MirrorEntry> b = ListScreen.builder(titleOf(p), () -> entries, MirrorEntry::placeId, MirrorEntry::name);
        b.title(e -> Component.literal(e.name()))
                .subtitle(MirrorScreens::subtitle)
                .icon(e -> new ItemStack(iconFor(e.category())))
                .rowHeight(24)
                .sort(Component.translatable("lumenmirror.sort.favorites"), MirrorSort.favoritesFirst(e -> Favorites.has(e.placeId())))
                .sort(Component.translatable("lumenmirror.sort.name"), MirrorSort.byName())
                .sort(Component.translatable("lumenmirror.sort.name_desc"), MirrorSort.byNameDescending())
                .sort(Component.translatable("lumenmirror.sort.category"), MirrorSort.byCategory())
                .sort(Component.translatable("lumenmirror.sort.dimension"), MirrorSort.byDimension())
                .sort(Component.translatable("lumenmirror.sort.reachable"), MirrorSort.reachableFirst())
                .filter(Component.translatable("lumenmirror.filter.category"), MirrorScreens::categoryChoices)
                .filter(Component.translatable("lumenmirror.filter.dimension"), MirrorScreens::dimensionChoices)
                .filter(Component.translatable("lumenmirror.filter.favorites"), MirrorScreens::favoriteChoices)
                .action(new ListView.RowAction<>(e -> Component.literal(Favorites.has(e.placeId()) ? "★" : "☆"), 20, e -> true, e -> {
                    Favorites.toggle(e.placeId());
                    if (current != null) current.refresh();
                }))
                .emptyText(Component.translatable("lumenmirror.screen.no_places"))
                .action(new ListView.RowAction<>(e -> Component.translatable(pending ? "lumenmirror.screen.working" : "lumenmirror.screen.teleport"),
                        92, e -> e.reachable() && !pending, MirrorScreens::request));
        if (LumenMirrorClient.canEdit) b.extra(Component.translatable("lumenmirror.screen.save"), MirrorScreens::openSave);
        current = b.build(null);
        Minecraft.getInstance().setScreenAndShow(current);
    }

    static void onResult(Minecraft mc, TeleportResultPayload r) {
        pending = false;
        if (r.ok()) {
            mc.setScreenAndShow(null);
            if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(r.message()));
        } else {
            Toasts.warn(Component.translatable("lumenmirror.screen.title"), Component.literal(r.message()));
            if (current != null && mc.gui.screen() == current) current.refresh();
        }
    }

    private static void openSave() {
        if (saving) return;
        Minecraft mc = Minecraft.getInstance();
        mc.setScreenAndShow(new SaveDialog(mc.gui.screen(), Component.translatable("lumenmirror.dialog.save_title"), false, d -> {
            if (!ClientPlayNetworking.canSend(SavePlacePayload.TYPE)) {
                Toasts.warn(Component.translatable("lumenmirror.screen.title"), Component.translatable("lumenmirror.no_server"));
                return;
            }
            saving = true;
            ClientPlayNetworking.send(new SavePlacePayload(SavePlacePayload.HERE, d.name(), d.category(), d.note(), ++nonce));
        }));
    }

    /** The marker block flow: the server asked for a name; the dialog opens straight over the game. */
    static void openMarker(Minecraft mc, long markerNonce) {
        mc.setScreenAndShow(new SaveDialog(new SaveDialog.Blank(), Component.translatable("lumenmirror.dialog.marker_title"), true, d -> {
            if (ClientPlayNetworking.canSend(SavePlacePayload.TYPE)) {
                ClientPlayNetworking.send(new SavePlacePayload(SavePlacePayload.MARKER, d.name(), d.category(), d.note(), markerNonce));
            }
        }));
    }

    static void onSaveResult(Minecraft mc, SavePlaceResultPayload r) {
        saving = false;
        if (r.ok()) {
            if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(r.message()));
        } else {
            Toasts.warn(Component.translatable("lumenmirror.screen.title"), Component.literal(r.message()));
        }
    }

    private static void request(MirrorEntry e) {
        if (pending) return;
        if (!ClientPlayNetworking.canSend(TeleportRequestPayload.TYPE)) {
            Toasts.warn(Component.translatable("lumenmirror.screen.title"), Component.translatable("lumenmirror.no_server"));
            return;
        }
        pending = true;
        ClientPlayNetworking.send(new TeleportRequestPayload(e.placeId(), ++nonce));
    }

    private static Component titleOf(OpenMirrorPayload p) {
        List<Component> parts = new ArrayList<>();
        switch (p.costMode()) {
            case "durability" -> {
                Component c = Component.translatable("lumenmirror.screen.cost", Component.translatable("lumenmirror.cost.durability", p.cost()));
                parts.add(p.crossExtra() > 0 ? c.copy().append(" (").append(Component.translatable("lumenmirror.screen.cost_cross", p.crossExtra())).append(")") : c);
                parts.add(Component.translatable("lumenmirror.screen.uses_left", p.usesLeft()));
            }
            case "xp" -> {
                Component c = Component.translatable("lumenmirror.screen.cost", Component.translatable("lumenmirror.cost.xp", p.cost()));
                parts.add(p.crossExtra() > 0 ? c.copy().append(" (").append(Component.translatable("lumenmirror.screen.cost_cross", p.crossExtra())).append(")") : c);
            }
            default -> parts.add(Component.translatable("lumenmirror.screen.cost", Component.translatable("lumenmirror.cost.none")));
        }
        if (p.cooldownSeconds() > 0) {
            parts.add(p.cooldownLeft() > 0 ? Component.translatable("lumenmirror.screen.cooldown_left", p.cooldownLeft())
                    : Component.translatable("lumenmirror.screen.cooldown", p.cooldownSeconds()));
        }
        Component t = Component.translatable("lumenmirror.screen.title");
        for (Component part : parts) t = t.copy().append(" | ").append(part);
        return t;
    }

    private static Component subtitle(MirrorEntry e) {
        Component dim = dimensionName(e.dimension());
        return e.reachable() ? dim : dim.copy().append(" - " + e.reason());
    }

    private static Component dimensionName(String dim) {
        return switch (dim) {
            case "minecraft:overworld" -> Component.translatable("lumenmirror.dimension.overworld");
            case "minecraft:the_nether" -> Component.translatable("lumenmirror.dimension.the_nether");
            case "minecraft:the_end" -> Component.translatable("lumenmirror.dimension.the_end");
            default -> Component.literal(dim);
        };
    }

    private static net.minecraft.world.item.Item iconFor(String category) {
        return switch (category) {
            case "base" -> Items.STRAW_BED;
            case "granja" -> Items.WHEAT;
            case "proyecto" -> Items.CRAFTING_TABLE;
            default -> Items.COMPASS;
        };
    }

    private static List<ListScreen.FilterChoice<MirrorEntry>> dimensionChoices() {
        List<ListScreen.FilterChoice<MirrorEntry>> out = new ArrayList<>();
        out.add(new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.dimension.all"), e -> true));
        for (String d : List.of("overworld", "the_nether", "the_end", "other")) {
            out.add(new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.dimension." + d), e -> MirrorSort.inDimension(e, d)));
        }
        return out;
    }

    private static List<ListScreen.FilterChoice<MirrorEntry>> favoriteChoices() {
        return List.of(
                new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.favorites.all"), e -> true),
                new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.favorites.only"), e -> Favorites.has(e.placeId())));
    }

    private static List<ListScreen.FilterChoice<MirrorEntry>> categoryChoices() {
        List<ListScreen.FilterChoice<MirrorEntry>> out = new ArrayList<>();
        out.add(new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.category.all"), e -> true));
        for (String c : CATEGORIES) {
            out.add(new ListScreen.FilterChoice<>(Component.translatable("lumenmirror.category." + c), e -> e.category().equals(c)));
        }
        return out;
    }
}
