package com.randommaxing.ui;

import com.randommaxing.engine.Skills;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.Set;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JPanel;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;

/**
 * "Maxing journey": one tile per skill. Green = 99, orange outline = in the current objective,
 * a fill bar shows how far the skill is toward 99.
 */
final class JourneyGrid extends JPanel
{
	JourneyGrid(SkillIcons icons, PanelSnapshot snap, Set<Skill> active)
	{
		super(new GridLayout(0, 6, 3, 3));
		setOpaque(false);
		for (Skill skill : Skills.TRAINABLE)
		{
			int xp = Skills.xp(snap.xp, skill);
			boolean maxed = Skills.isMaxed(xp);
			boolean enabled = snap.enabledSkills.contains(skill);
			Tile t = new Tile(enabled || maxed ? icons.small(skill) : icons.dim(skill),
				Math.min(1.0, xp / (double) Skills.MAX_XP), maxed, active.contains(skill));
			t.setToolTipText(String.format("<html><b>%s</b> – level %d<br>%s XP to 99%s</html>",
				skill.getName(), Skills.level(xp), UiKit.num(Skills.xpToMax(xp)),
				enabled ? "" : "<br><i>excluded from assignments</i>"));
			add(t);
		}
	}

	private static final class Tile extends JComponent
	{
		private final ImageIcon icon;
		private final double fraction;
		private final boolean maxed;
		private final boolean active;

		Tile(ImageIcon icon, double fraction, boolean maxed, boolean active)
		{
			this.icon = icon;
			this.fraction = fraction;
			this.maxed = maxed;
			this.active = active;
			setPreferredSize(new Dimension(34, 34));
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			g.setColor(maxed ? new Color(30, 70, 30) : ColorScheme.DARKER_GRAY_COLOR);
			g.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);

			int ix = (w - icon.getIconWidth()) / 2;
			int iy = (h - 5 - icon.getIconHeight()) / 2;
			icon.paintIcon(this, g, ix, iy);

			// Progress toward 99 along the bottom edge.
			int barW = w - 6;
			g.setColor(ColorScheme.DARK_GRAY_COLOR);
			g.fillRect(3, h - 5, barW, 3);
			g.setColor(maxed ? UiKit.COMPLETE : active ? UiKit.ACTIVE : ColorScheme.LIGHT_GRAY_COLOR.darker());
			g.fillRect(3, h - 5, (int) Math.round(barW * fraction), 3);

			if (active || maxed)
			{
				g.setStroke(new BasicStroke(active ? 2f : 1f));
				g.setColor(active ? UiKit.ACTIVE : UiKit.COMPLETE);
				g.drawRoundRect(1, 1, w - 3, h - 3, 6, 6);
			}
			g.dispose();
		}
	}
}
