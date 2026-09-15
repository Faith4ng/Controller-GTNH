package com.controllergtnh.client;

import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

final class GuiHighlightRenderer {

    /** Colour of the focus box around a button: near opaque, since it is what carries at a glance. */
    private static final int FOCUS_EDGE_COLOUR = 0xE6FFFFFF;

    /** Opaque white used by the slot's detached inset crop marks. */
    private static final int FOCUS_BRACKET_COLOUR = 0xFFFFFFFF;

    /** Subtle black drop shadow shifted one pixel down and right from the slot marks. */
    private static final int FOCUS_BRACKET_SHADOW = 0x40000000;

    /** Dark halo drawn outside the box, so its edge still reads on light screens. */
    private static final int FOCUS_SHADOW = 0x90000000;

    /** Thickness of that halo, in GUI pixels. */
    private static final float FOCUS_SHADOW_SIZE = 1f;

    /** Thickness of every focus mark, in GUI pixels. Drawn as quads, so it is honoured. */
    private static final float FOCUS_EDGE = 2f;

    /** Distance between each slot edge and its inset focus marks, in GUI pixels. */
    private static final float FOCUS_MARK_INSET = 1f;

    /** Empty corner pixel separating each horizontal and vertical mark. */
    private static final float FOCUS_MARK_GAP = 1f;

    /** Length of each detached slot mark, in GUI pixels. */
    private static final float FOCUS_MARK_LENGTH = 3f;

    /** Thickness of each detached slot mark, in GUI pixels. */
    private static final float FOCUS_MARK_THICKNESS = 1f;

    private GuiHighlightRenderer() {}

    static void drawButtonFocus(float centreX, float centreY, float width, float height) {
        // Drawn a little outside the target and thicker than a hairline: a one-pixel box around a
        // button competes with the button's own border instead of standing out from it.
        float pad = 1.5f;
        drawBox(centreX - width / 2f - pad, centreY - height / 2f - pad, width + pad * 2f, height + pad * 2f);
    }

    static void drawSlotFocus(float centreX, float centreY, float width, float height) {
        // Slots get detached inset crop marks; everything else keeps the box.
        drawBrackets(centreX - width / 2f, centreY - height / 2f, width, height);
    }

    static void drawSnap(float left, float top, float width, float height) {
        drawBox(left, top, width, height);
    }

    /**
     * Draws the focus box used for buttons: a solid edge, a dark halo just outside it, and nothing
     * inside.
     *
     * <p>
     * Deliberately hollow. An earlier version tinted the whole rectangle the way the hotbar tints the
     * selected slot, but over a button that already has its own backdrop the tint only muddied the
     * label underneath -- and a player is reading the edge, not the fill.
     *
     * <p>
     * The edge is four quads rather than a thick line. {@code glLineWidth} is clamped to one pixel by
     * enough drivers that it is not something to build the one piece of UI that has to be visible out
     * of.
     */
    private static void drawBox(float left, float top, float width, float height) {
        float pad = 1f;
        float x = left - pad;
        float y = top - pad;
        float w = width + pad * 2f;
        float h = height + pad * 2f;
        float e = FOCUS_EDGE;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        // GuiContainer tooltips leave standard item lighting enabled. Without this, OpenGL lights
        // these screen-space quads at the light model's 0.4 ambient level (#666666 for white).
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        // A dark halo just outside the edge: a white box on its own disappears against the light grey
        // of a stone button, and the halo gives the edge something to sit on.
        float s = FOCUS_SHADOW_SIZE;
        rect(tessellator, x - s, y - s, w + s * 2f, s, FOCUS_SHADOW);
        rect(tessellator, x - s, y + h, w + s * 2f, s, FOCUS_SHADOW);
        rect(tessellator, x - s, y, s, h, FOCUS_SHADOW);
        rect(tessellator, x + w, y, s, h, FOCUS_SHADOW);
        rect(tessellator, x, y, w, e, FOCUS_EDGE_COLOUR);
        rect(tessellator, x, y + h - e, w, e, FOCUS_EDGE_COLOUR);
        rect(tessellator, x, y + e, e, h - e * 2f, FOCUS_EDGE_COLOUR);
        rect(tessellator, x + w - e, y + e, e, h - e * 2f, FOCUS_EDGE_COLOUR);
        tessellator.draw();
        GL11.glPopAttrib();
    }

    /** Draws detached inset crop marks with a subtle one-pixel down-right shadow. */
    private static void drawBrackets(float x, float y, float w, float h) {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        // A hovered slot can leave standard item lighting enabled after drawing its tooltip. Lighting
        // and fog must stay off or their colour modulation turns opaque white into grey again.
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        focusMarks(tessellator, x, y, w, h, 1f, 1f, FOCUS_BRACKET_SHADOW);
        focusMarks(tessellator, x, y, w, h, 0f, 0f, FOCUS_BRACKET_COLOUR);
        tessellator.draw();
        GL11.glPopAttrib();
    }

    /** Queues the eight detached inset crop marks into an open tessellator. */
    private static void focusMarks(Tessellator tessellator, float x, float y, float w, float h, float dx, float dy,
        int colour) {
        float i = FOCUS_MARK_INSET;
        float g = FOCUS_MARK_GAP;
        float a = FOCUS_MARK_LENGTH;
        float e = FOCUS_MARK_THICKNESS;
        rect(tessellator, x + i + g + dx, y + i + dy, a, e, colour);
        rect(tessellator, x + i + dx, y + i + g + dy, e, a, colour);
        rect(tessellator, x + w - i - g - a + dx, y + i + dy, a, e, colour);
        rect(tessellator, x + w - i - e + dx, y + i + g + dy, e, a, colour);
        rect(tessellator, x + i + g + dx, y + h - i - e + dy, a, e, colour);
        rect(tessellator, x + i + dx, y + h - i - g - a + dy, e, a, colour);
        rect(tessellator, x + w - i - g - a + dx, y + h - i - e + dy, a, e, colour);
        rect(tessellator, x + w - i - e + dx, y + h - i - g - a + dy, e, a, colour);
    }

    /** Queues one flat rectangle into an open tessellator. */
    private static void rect(Tessellator tessellator, float x, float y, float width, float height, int argb) {
        tessellator.setColorRGBA_F(
            ((argb >> 16) & 0xFF) / 255f,
            ((argb >> 8) & 0xFF) / 255f,
            (argb & 0xFF) / 255f,
            ((argb >>> 24) & 0xFF) / 255f);
        tessellator.addVertex(x, y + height, 0.0);
        tessellator.addVertex(x + width, y + height, 0.0);
        tessellator.addVertex(x + width, y, 0.0);
        tessellator.addVertex(x, y, 0.0);
    }
}
