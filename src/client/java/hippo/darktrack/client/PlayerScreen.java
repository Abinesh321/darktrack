package hippo.darktrack.client;

import hippo.darktrack.MediaKeys;
import hippo.darktrack.MediaSession;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public class PlayerScreen extends Screen {
    private static final int CARD_W = 250;
    private static final int CARD_H = 118;
    private static final int COVER = 56;
    private static final float TIME_SCALE = 0.75f;

    // card colors (the first two digits are the see-through amount: FF = solid, 00 = invisible)
    private static final int CARD_COLOR = 0x9014141E;
    private static final int BORDER_COLOR = 0x9055FF55;

    // true = darken the game behind the card, false = leave it bright
    private static final boolean DIM_BACKGROUND = false;

    // icon sizes (1 = same as the mini HUD, 2 = twice as big)
    private static final int ICON_SIDE = 1;   // Prev and Next
    private static final int ICON_MAIN = 2;   // Play/Pause

    // which icon a button shows
    private static final int PREV = 0, PLAY = 1, NEXT = 2;

    // one of our icon buttons: where it is, what it shows, and when it was last clicked
    private static class IconBtn {
        final int kind, x, y, w, h;
        long flashAt = 0;

        IconBtn(int kind, int x, int y, int w, int h) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private final List<IconBtn> iconButtons = new ArrayList<>();
    private final Screen parent;
    private SeekSlider slider;

    private int cardX, cardY;
    private int rowY, trackX, trackW, timeW;

    private boolean pendingSeek = false;
    private long lastUserChange = 0;
    private long lastSeekAt = 0;

    public PlayerScreen(Screen parent) {
        super(Component.literal("Now Playing"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    protected void init() {
        iconButtons.clear();
        cardX = this.width / 2 - CARD_W / 2;
        cardY = this.height / 2 - CARD_H / 2;

        // track row: small time, thin track, small time
        timeW = (int) Math.ceil(this.font.width("88:88") * TIME_SCALE);
        rowY = cardY + 98;
        trackX = cardX + 12 + timeW + 5;
        trackW = (cardX + CARD_W - 12 - timeW - 5) - trackX;

        // the real slider sits invisibly over the track
        slider = new SeekSlider(trackX, rowY - 2, trackW, 12, () -> {
            lastUserChange = System.currentTimeMillis();
            pendingSeek = true;
        });
        slider.setAlpha(0.0f);
        this.addRenderableWidget(slider);

        // Prev / Play-Pause / Next, centered, above the track
        int gap = 14;
        int bw = 26;
        int total = bw * 3 + gap * 2;
        int x = this.width / 2 - total / 2;
        int midX = x + bw + gap;
        int rightX = midX + bw + gap;
        int ctrlY = cardY + 74;

        addIconButton(PREV, MediaKeys.PREVIOUS, x, ctrlY, bw, 20);
        addIconButton(PLAY, MediaKeys.PLAY_PAUSE, midX, ctrlY, bw, 20);
        addIconButton(NEXT, MediaKeys.NEXT, rightX, ctrlY, bw, 20);
    }

    // An invisible real button (it does the clicking) with our icon drawn in its place.
    private void addIconButton(int kind, byte key, int x, int y, int w, int h) {
        IconBtn icon = new IconBtn(kind, x, y, w, h);
        iconButtons.add(icon);

        Button click = Button.builder(Component.empty(), b -> {
                    MediaKeys.press(key);
                    icon.flashAt = System.currentTimeMillis();
                })
                .bounds(x, y, w, h).build();
        click.setAlpha(0.0f);
        this.addRenderableWidget(click);
    }

    @Override
    public void tick() {
        long end = MediaSession.getEndMs();
        long now = System.currentTimeMillis();
        slider.active = end > 0;

        if (pendingSeek && now - lastUserChange > 400 && end > 0) {
            // the user stopped moving the slider: do one seek
            MediaSession.seekTo((long) (slider.getProgress() * end));
            pendingSeek = false;
            lastSeekAt = now;
        } else if (!pendingSeek && now - lastSeekAt > 1500 && end > 0) {
            // otherwise follow the song
            slider.setProgress((double) MediaSession.getElapsedMs() / end);
        }
    }

    // Draws the background and everything except the (invisible) buttons.
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (DIM_BACKGROUND) {
            super.extractBackground(graphics, mouseX, mouseY, partialTick);   // dims the game behind
        }

        // card with a border (both a little see-through)
        graphics.fill(cardX - 1, cardY - 1, cardX + CARD_W + 1, cardY + CARD_H + 1, BORDER_COLOR);
        graphics.fill(cardX, cardY, cardX + CARD_W, cardY + CARD_H, CARD_COLOR);

        Font font = this.font;

        // album cover (or a grey square if there isn't one)
        int coverX = cardX + 12;
        int coverY = cardY + 12;
        graphics.fill(coverX, coverY, coverX + COVER, coverY + COVER, 0xFF2A2A3A);
        Identifier cover = CoverTexture.get();
        if (cover != null) {
            int w = CoverTexture.getWidth();
            int h = CoverTexture.getHeight();
            graphics.blit(RenderPipelines.GUI_TEXTURED, cover, coverX, coverY, 0, 0,
                    COVER, COVER, w, h, w, h);
        }

        // song name (larger), artist, album, to the right of the cover
        int textX = coverX + COVER + 10;
        int textW = cardX + CARD_W - 12 - textX;

        String songTitle = MediaSession.getTitle();
        float scale = 1.25f;
        String shown = fit(font, songTitle.isEmpty() ? "Nothing playing" : songTitle,
                (int) (textW / scale));
        scaledText(graphics, font, shown, textX, coverY + 4, scale, 0xFFFFFFFF);

        String artist = MediaSession.getArtist();
        if (!artist.isEmpty()) {
            graphics.text(font, fit(font, artist, textW), textX, coverY + 20, 0xFFAAAAAA, true);
        }

        String album = MediaSession.getAlbum();
        if (!album.isEmpty()) {
            float small = 0.8f;
            scaledText(graphics, font, fit(font, album, (int) (textW / small)),
                    textX, coverY + 34, small, 0xFF777790);
        }

        // track row
        long end = MediaSession.getEndMs();
        double progress = 0.0;
        if (end > 0) {
            progress = pendingSeek ? slider.getProgress() : (double) MediaSession.getElapsedMs() / end;
            progress = Math.max(0.0, Math.min(1.0, progress));
        }
        long shownMs = pendingSeek ? (long) (progress * end) : MediaSession.getElapsedMs();

        String left = formatTime(shownMs);
        String right = formatTime(end);
        int rightW = (int) Math.ceil(font.width(right) * TIME_SCALE);
        scaledText(graphics, font, left, cardX + 12, rowY + 1, TIME_SCALE, 0xFFAAAAAA);
        scaledText(graphics, font, right, cardX + CARD_W - 12 - rightW, rowY + 1, TIME_SCALE, 0xFFAAAAAA);

        int filled = (int) (trackW * progress);
        int color = MediaSession.isPlaying() ? 0xFF55FF55 : 0xFFFFAA00;
        graphics.fill(trackX, rowY + 3, trackX + trackW, rowY + 6, 0xFF555555);
        graphics.fill(trackX, rowY + 3, trackX + filled, rowY + 6, color);
        if (pendingSeek) {
            graphics.fill(trackX + filled - 1, rowY + 1, trackX + filled + 2, rowY + 8, 0xFFFFFFFF);
        }

        // icons only, no boxes: they change color on hover and flash yellow when clicked
        long now = System.currentTimeMillis();
        for (IconBtn b : iconButtons) {
            boolean hovered = mouseX >= b.x && mouseX < b.x + b.w && mouseY >= b.y && mouseY < b.y + b.h;
            boolean flashing = now - b.flashAt < 150;

            int iconColor;
            if (flashing) iconColor = 0xFFFFFF55;
            else if (b.kind == PLAY) iconColor = hovered ? 0xFF8CFF8C : 0xFF55FF55;
            else iconColor = hovered ? 0xFFFFFFFF : 0xFFAAAAAA;

            drawIcon(graphics, b.kind, b.x + b.w / 2, b.y + b.h / 2, iconColor);
        }
    }

    private void drawIcon(GuiGraphicsExtractor g, int kind, int cx, int cy, int color) {
        switch (kind) {
            case PREV -> drawPrev(g, cx, cy, ICON_SIDE, color);
            case NEXT -> drawNext(g, cx, cy, ICON_SIDE, color);
            case PLAY -> {
                if (MediaSession.isPlaying()) drawPauseBars(g, cx, cy, ICON_MAIN, color);
                else drawPlayTriangle(g, cx, cy, ICON_MAIN, color);
            }
            default -> { }
        }
    }

    // |<  (u = size of one "pixel" of the icon)
    private static void drawPrev(GuiGraphicsExtractor g, int cx, int cy, int u, int color) {
        int x0 = cx - 3 * u;
        g.fill(x0, cy - 3 * u, x0 + u, cy + 4 * u, color);
        for (int k = 0; k < 4; k++) {
            g.fill(x0 + u + k * u, cy - 3 * u + (3 - k) * u,
                    x0 + u + (k + 1) * u, cy + 4 * u - (3 - k) * u, color);
        }
    }

    // >|
    private static void drawNext(GuiGraphicsExtractor g, int cx, int cy, int u, int color) {
        int x0 = cx - 2 * u;
        for (int k = 0; k < 4; k++) {
            g.fill(x0 + k * u, cy - 3 * u + k * u, x0 + (k + 1) * u, cy + 4 * u - k * u, color);
        }
        g.fill(x0 + 4 * u, cy - 3 * u, x0 + 5 * u, cy + 4 * u, color);
    }

    private static void drawPlayTriangle(GuiGraphicsExtractor g, int cx, int cy, int u, int color) {
        int x0 = cx - 2 * u;
        for (int k = 0; k < 4; k++) {
            g.fill(x0 + k * u, cy - 3 * u + k * u, x0 + (k + 1) * u, cy + 4 * u - k * u, color);
        }
    }

    private static void drawPauseBars(GuiGraphicsExtractor g, int cx, int cy, int u, int color) {
        g.fill(cx - 3 * u, cy - 3 * u, cx - u, cy + 4 * u, color);
        g.fill(cx + u, cy - 3 * u, cx + 3 * u, cy + 4 * u, color);
    }

    private static void scaledText(GuiGraphicsExtractor graphics, Font font, String text,
                                   int x, int y, float scale, int color) {
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        graphics.text(font, text, 0, 0, color, true);
        pose.popMatrix();
    }

    private static String formatTime(long ms) {
        long s = ms / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    private static String fit(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + "...") > maxWidth) {
            end--;
        }
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end) + "...";
    }

    // A slider that has no text and tells us when the user changes it.
    private static class SeekSlider extends AbstractSliderButton {
        private final Runnable onUserChange;

        SeekSlider(int x, int y, int w, int h, Runnable onUserChange) {
            super(x, y, w, h, Component.empty(), 0.0);
            this.onUserChange = onUserChange;
        }

        @Override
        protected void updateMessage() {
            this.setMessage(Component.empty());
        }

        @Override
        protected void applyValue() {
            if (onUserChange != null) onUserChange.run();
        }

        double getProgress() {
            return this.value;
        }

        void setProgress(double p) {
            this.value = Math.max(0.0, Math.min(1.0, p));
        }
    }
}