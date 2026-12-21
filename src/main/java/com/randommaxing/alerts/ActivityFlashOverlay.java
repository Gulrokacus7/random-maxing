package com.randommaxing.alerts;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** A full-screen overlay that briefly glows the screen edges when an alert fires. It only draws. */
public final class ActivityFlashOverlay extends Overlay
{
	private final Client client;
	private Color color = Color.WHITE;
	private FlashStrength strength = FlashStrength.MEDIUM;
	private long start;
	private long duration = 1;

	public ActivityFlashOverlay(Client client)
	{
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	/** Starts (or restarts) a flash of the given color and strength lasting durationMillis from nowMillis. */
	public void flash(Color color, FlashStrength strength, long durationMillis, long nowMillis)
	{
		this.color = color;
		this.strength = strength;
		this.start = nowMillis;
		this.duration = Math.max(1, durationMillis);
	}

	/** Whether a flash is still running at nowMillis. */
	public boolean isFlashing(long nowMillis)
	{
		return nowMillis < start + duration;
	}

	/** Brightness 0..1 of a flash: two soft pulses that fade out over the duration. */
	public static float brightness(long elapsed, long duration)
	{
		if (elapsed < 0 || elapsed >= duration)
		{
			return 0f;
		}
		double p = elapsed / (double) duration;
		return (float) ((0.5 - 0.5 * Math.cos(p * 4 * Math.PI)) * (1 - p));
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long now = System.currentTimeMillis();
		if (!isFlashing(now))
		{
			return null;
		}
		float b = brightness(now - start, duration);
		int w = client.getCanvasWidth();
		int h = client.getCanvasHeight();
		if (strength.getFillAlpha() > 0)
		{
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), clamp((int) (255 * strength.getFillAlpha() * b))));
			g.fillRect(0, 0, w, h);
		}
		int border = strength.getBorder();
		for (int i = 0; i < border; i++)
		{
			float alpha = strength.getEdgeAlpha() * b * (1 - i / (float) border);
			g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), clamp((int) (255 * alpha))));
			g.drawRect(i, i, w - 1 - 2 * i, h - 1 - 2 * i);
		}
		return null;
	}

	private static int clamp(int alpha)
	{
		return Math.max(0, Math.min(255, alpha));
	}
}
