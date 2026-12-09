package dev.lumenmc.mirror.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.ui.dialog.Modal;
import dev.lumenmc.ui.layout.Column;
import dev.lumenmc.ui.layout.Rect;
import dev.lumenmc.ui.layout.Row;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/** Name, category (base or otro) and note of a place to save. The server validates again; this only saves typing mistakes. */
final class SaveDialog extends Modal {
    record Data(String name, String category, String note) {
    }

    private static final List<String> CATEGORIES = List.of("base", "otro");

    private final Consumer<Data> onDone;
    private final boolean overWorld;
    private int category;
    private EditBox name;
    private EditBox note;
    private Button ok;

    /** @param overWorld true when there is no screen underneath (the marker block flow): closing then returns to the game */
    SaveDialog(Screen parent, Component title, boolean overWorld, Consumer<Data> onDone) {
        super(title, parent);
        this.overWorld = overWorld;
        this.onDone = onDone;
    }

    /** A screen that draws nothing, the parent of a dialog opened straight over the game. */
    static final class Blank extends Screen {
        Blank() {
            super(Component.empty());
        }

        @Override
        public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            // nothing: the game shows through
        }
    }

    @Override
    protected int contentWidth() {
        return 220;
    }

    @Override
    protected int contentHeight() {
        return (theme().buttonHeight() + 4) * 4;
    }

    @Override
    protected void build(Rect content) {
        int bh = theme().buttonHeight();
        Column col = new Column(content, 4);
        Rect r = col.next(bh);
        name = new EditBox(font, r.x(), r.y(), r.w(), bh, Component.translatable("lumenmirror.dialog.name"));
        name.setMaxLength(dev.lumenmc.mirror.save.SaveValidator.NAME_MAX);
        name.setHint(Component.translatable("lumenmirror.dialog.name"));
        name.setResponder(s -> refresh());
        addRenderableWidget(name);
        setInitialFocus(name);
        r = col.next(bh);
        addRenderableWidget(Button.builder(categoryLabel(), b -> {
            category = (category + 1) % CATEGORIES.size();
            b.setMessage(categoryLabel());
        }).bounds(r.x(), r.y(), r.w(), bh).build());
        r = col.next(bh);
        note = new EditBox(font, r.x(), r.y(), r.w(), bh, Component.translatable("lumenmirror.dialog.note"));
        note.setMaxLength(300);
        note.setHint(Component.translatable("lumenmirror.dialog.note"));
        addRenderableWidget(note);
        r = col.next(bh);
        List<Rect> cells = Row.split(r, 2, theme().gap());
        ok = addRenderableWidget(Button.builder(Component.translatable("gui.ok"), b -> submit())
                .bounds(cells.get(0).x(), r.y(), cells.get(0).w(), bh).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> close())
                .bounds(cells.get(1).x(), r.y(), cells.get(1).w(), bh).build());
        refresh();
    }

    private Component categoryLabel() {
        return Component.translatable("lumenmirror.dialog.category", Component.translatable("lumenmirror.category." + CATEGORIES.get(category)));
    }

    private void refresh() {
        if (ok != null && name != null) ok.active = !name.getValue().isBlank();
    }

    private void submit() {
        if (name.getValue().isBlank()) return;
        onDone.accept(new Data(name.getValue().strip(), CATEGORIES.get(category), note.getValue().strip()));
        finish();
    }

    @Override
    protected void close() {
        if (overWorld) minecraft.setScreenAndShow(null);
        else super.close();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            submit();
            return true;
        }
        return super.keyPressed(event);
    }
}
