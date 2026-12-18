package com.randommaxing.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.Icon;

/**
 * A clog in the skill list with a dot on its top-right corner: gold = needed, silver = optional. Paints the item image each time, so an image that's still loading shows once it arrives.
 */
final class ClogIcon implements Icon
{
	static final Color GOLD = new Color(255, 190, 40);
	static final Color SILVER = new Color(185, 190, 200);
	private final BufferedImage img;
	private final boolean optional;

	ClogIcon(BufferedImage img, boolean optional)
	{
		this.img = img;
		this.optional = optional;
	}

	@Override
	public void paintIcon(Component c, Graphics g0, int x, int y)
	{
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.drawImage(img, x, y, null);
		int d = 6;
		int dx = x + getIconWidth() - d;
		g.setColor(new Color(20, 20, 20));
		g.fillOval(dx - 1, y - 1, d + 2, d + 2);
		g.setColor(optional ? SILVER : GOLD);
		g.fillOval(dx, y, d, d);
		g.dispose();
	}

	@Override
	public int getIconWidth()
	{
		return img.getWidth();
	}

	@Override
	public int getIconHeight()
	{
		return img.getHeight();
	}
}
