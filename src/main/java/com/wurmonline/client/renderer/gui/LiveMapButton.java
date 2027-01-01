package com.wurmonline.client.renderer.gui;

import java.util.function.BooleanSupplier;

import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.resources.textures.Texture;

/**
 * A picture button for the Livemap button column (Ago's original, put back in 2.0.5).
 * Draws the background picture, then an optional game icon on top of it, then an optional
 * on/off frame: green when on, red when off.
 */
public class LiveMapButton extends WButton {

	private final Texture texture;
	private final Texture icon;
	private final BooleanSupplier state;

	public LiveMapButton(final String label, final String hoverString, int width, int height, Texture texture, final ButtonListener buttonListener) {
		this(label, hoverString, width, height, texture, null, null, buttonListener);
	}

	public LiveMapButton(final String label, final String hoverString, int width, int height, Texture texture, Texture icon, BooleanSupplier state, final ButtonListener buttonListener) {
		super(label, buttonListener);
		if (!hoverString.isEmpty()) {
			this.setHoverString(hoverString);
		}

		this.sizeFlags = 0;
		setInitialSize(width, height, false);
		this.sizeFlags = FlexComponent.FIXED_WIDTH | FlexComponent.FIXED_HEIGHT;

		this.texture = texture;
		this.icon = icon;
		this.state = state;
	}

	@Override
	protected void renderComponent(Queue queue, final float alpha) {
		if (!this.hoverMode || this.hovered) {
			float r2 = this.r;
			float g2 = this.g;
			float b2 = this.b;
			if ((this.isCloseHovered || this.isDown) && this.isEnabled()) {
				r2 /= 2.0f;
				g2 /= 2.0f;
				b2 /= 2.0f;
			}
			if (this.texture != null) {
				this.drawTexture(queue, this.texture, r2, g2, b2, 1.0f, this.x, this.y, this.width, this.height, 0, 0, 256, 256);
			}
			if (this.icon != null) {
				// 3 of 32 pixels free on each side, so the wood shows around the icon
				int inset = Math.max(1, Math.round(this.width * 3f / 32f));
				int size = Math.min(this.width, this.height) - 2 * inset;   // square, in the middle
				this.drawTexture(queue, this.icon, r2, g2, b2, 1.0f, this.x + (this.width - size) / 2, this.y + (this.height - size) / 2, size, size, 0, 0, 256, 256);
			}
			if (this.state != null) {
				boolean on = this.state.getAsBoolean();
				// on RGB 77,255,77 (#4DFF4D), off RGB 255,77,77 (#FF4D4D): the colours the text buttons used
				float fr = on ? 0.3f : 1.0f, fg = on ? 1.0f : 0.3f, fb = 0.3f;
				// 1 pixel, 2 only when the window is made about twice as big
				int t = Math.max(1, this.width / 48);
				this.fillRect(queue, fr, fg, fb, 1.0f, this.x, this.y, this.width, t);
				this.fillRect(queue, fr, fg, fb, 1.0f, this.x, this.y + this.height - t, this.width, t);
				this.fillRect(queue, fr, fg, fb, 1.0f, this.x, this.y + t, t, this.height - 2 * t);
				this.fillRect(queue, fr, fg, fb, 1.0f, this.x + this.width - t, this.y + t, t, this.height - 2 * t);
			}
		}
		if (this.label != null && !this.label.isEmpty()) {
			final int yo2 = ((this.isCloseHovered || this.isDown) && this.isEnabled()) ? 1 : 0;
			final float c = ((this.isCloseHovered || this.isDown) && this.isEnabled()) ? 0.8f : 1.0f;
			this.text.moveTo(this.x + 4 + 0, this.y + this.text.getHeight() + yo2 + 0);
			this.text.paint(queue, this.label, this.rText * c, this.gText * c, this.bText * c, 1.0f);
		}
	}
}
