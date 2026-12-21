package com.randommaxing.bonus;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import net.runelite.api.MenuAction;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The in-game progress box: your main objective (with the items you're hunting, if you picked any)
 * and the bonus objective on show. A new bonus makes the box glow until you click it. Only draws;
 * clicks and the right-click hide options are handled by the plugin.
 */
public final class BonusOverlay extends Overlay
{
	/** "Hide for 1h" etc. */
	public static final int[] HIDE_MINUTES = {60, 90, 120};
	/**
	 * The Shift+right-click menu: one entry per target, each opening a submenu (filled in by the plugin's
	 * onMenuOpened from {@link BoxMenu}). Both boxes list all three, so either box can manage the other.
	 */
	public static final String[] MENU_GROUPS = {"XP Tracker", "Bonus objectives", "Both"};
	/** The name in each box's right-click menu; it tells the two boxes apart. */
	public static final String TARGET = "Random Maxing";
	public static final String OWN_TARGET = "Random Maxing bonus";

	/** What the box shows; null hides it. */
	public static final class View
	{
		/** Main objective: title, progress line, fraction 0-1 (negative = no bar), and item icons. */
		public final String mainTitle;
		public final String mainProgress;
		public final double mainFraction;
		public final List<BufferedImage> icons;
		/** Skill icons shown beside the main title (one per skill in the objective). */
		public List<BufferedImage> skillIcons = Collections.emptyList();
		/** Bonus objective (null category = none). */
		public final String category;
		public final String title;
		public final String progress;
		public final boolean acknowledged;
		/** The other activities that are ready too: title and progress of each. */
		public List<String[]> more = Collections.emptyList();
		/** "Ready soon: herbs in 25m", or null. */
		public String soon;
		/** The Activity alerts switch at the top of the box, or null for none (the separate bonus box). */
		public Boolean alertsOn;
		/** The glow of a new bonus. */
		public GlowColor glowColor = GlowColor.GOLD;
		public GlowStrength glowStrength = GlowStrength.NORMAL;

		public View(String mainTitle, String mainProgress, double mainFraction, List<BufferedImage> icons,
			String category, String title, String progress, boolean acknowledged)
		{
			this.mainTitle = mainTitle;
			this.mainProgress = mainProgress;
			this.mainFraction = mainFraction;
			this.icons = icons == null ? Collections.emptyList() : icons;
			this.category = category;
			this.title = title;
			this.progress = progress;
			this.acknowledged = acknowledged;
		}

		/** A bonus box only (no main objective). */
		public View(String category, String title, String progress, boolean acknowledged)
		{
			this(null, null, -1, null, category, title, progress, acknowledged);
		}

		public boolean glowing()
		{
			return category != null && !acknowledged;
		}
	}

	static final int WIDTH = 190;
	private static final int PAD = 6;
	private static final int GAP = 4;
	private static final int ICON = 28;
	private static final int SKILL = 16;
	private static final Color BG = new Color(30, 30, 30, 215);
	private static final Color GOLD = new Color(255, 190, 40);
	private static final Color ORANGE = new Color(255, 144, 64);
	private static final Color MUTED = new Color(170, 170, 170);
	private static final Color BAR_BG = new Color(60, 60, 60);
	private static final Color BAR = new Color(255, 152, 31);
	private static final Color PILL_ON = new Color(40, 150, 70);
	private static final Color PILL_OFF = new Color(75, 75, 75);

	private final Supplier<View> view;
	private final String name;
	/** Where the Activity alerts row was drawn (inside the box), or null. Read by the plugin's mouse listener. */
	private volatile Rectangle pill;

	public BonusOverlay(Supplier<View> view)
	{
		this(view, "BonusOverlay", TARGET);
	}

	/** RuneLite saves where you drag a box under its name, so each box needs its own. */
	public BonusOverlay(Supplier<View> view, String name, String target)
	{
		this.view = view;
		this.name = name;
		setPosition(OverlayPosition.TOP_LEFT);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
		// Each gets its choices as a submenu when the menu opens (the plugin's onMenuOpened).
		for (String option : MENU_GROUPS)
		{
			getMenuEntries().add(new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY, option, target));
		}
	}

	@Override
	public String getName()
	{
		return name;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		View v = view.get();
		pill = null;
		if (v == null || (v.mainTitle == null && v.category == null))
		{
			return null;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics small = g.getFontMetrics();
		g.setFont(FontManager.getRunescapeFont());
		FontMetrics big = g.getFontMetrics();
		int inner = WIDTH - 2 * PAD;

		int skillW = v.skillIcons.isEmpty() ? 0 : Math.min(3, v.skillIcons.size()) * (SKILL + 2) + 2;
		List<String> mainLines = v.mainTitle == null ? Collections.emptyList() : wrap(v.mainTitle, big, inner - skillW);
		List<List<String>> bonusTitles = new ArrayList<>();
		List<String> bonusProgress = new ArrayList<>();
		if (v.category != null)
		{
			bonusTitles.add(wrap(v.title, big, inner));
			bonusProgress.add(v.progress);
			for (String[] m : v.more)
			{
				bonusTitles.add(wrap(m[0], big, inner));
				bonusProgress.add(m[1]);
			}
		}
		List<String> soonLines = v.category == null || v.soon == null ? Collections.emptyList() : wrap(v.soon, small, inner);
		int perRow = Math.max(1, inner / (ICON + 2));
		int iconRows = v.icons.isEmpty() ? 0 : (v.icons.size() + perRow - 1) / perRow;

		int h = PAD;
		int pillRow = v.alertsOn != null ? small.getHeight() + 6 : 0;
		h += pillRow;
		if (v.mainTitle != null)
		{
			h += small.getHeight() + Math.max(mainLines.size() * big.getHeight(), skillW > 0 ? SKILL + 2 : 0) + small.getHeight() + (v.mainFraction >= 0 ? 6 : 0)
				+ iconRows * (ICON + 2);
		}
		if (v.category != null)
		{
			h += (v.mainTitle != null ? 8 : 0) + small.getHeight() + (v.glowing() ? small.getHeight() : 0);
			for (List<String> t : bonusTitles)
			{
				h += t.size() * big.getHeight() + small.getHeight();
			}
			h += (bonusTitles.size() - 1) * GAP + (soonLines.isEmpty() ? 0 : GAP + soonLines.size() * small.getHeight());
		}
		h += PAD;

		float pulse = v.glowing() ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0)) : 0f;
		Color glow = v.glowColor.getColor();
		g.setColor(BG);
		g.fillRoundRect(0, 0, WIDTH, h, 8, 8);
		if (v.glowing())
		{
			if (v.glowStrength.fill > 0)
			{
				g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), (int) (255 * v.glowStrength.fill * pulse)));
				g.fillRoundRect(0, 0, WIDTH, h, 8, 8);
			}
			int rings = v.glowStrength.rings;
			for (int i = rings; i >= 1; i--)
			{
				g.setColor(new Color(glow.getRed(), glow.getGreen(), glow.getBlue(), (int) (120 * pulse * (rings + 1 - i) / rings)));
				g.setStroke(new BasicStroke(i * 2f));
				g.drawRoundRect(0, 0, WIDTH - 1, h - 1, 8, 8);
			}
		}
		g.setStroke(new BasicStroke(1.5f));
		g.setColor(v.glowing() ? blend(blend(BAR_BG, glow, 0.5f), glow, pulse) : new Color(120, 100, 60));
		g.drawRoundRect(0, 0, WIDTH - 1, h - 1, 8, 8);

		int y = PAD;
		if (v.alertsOn != null)
		{
			y = pillRow(g, small, v.alertsOn, y);
		}
		if (v.mainTitle != null)
		{
			y = header(g, small, "RANDOM MAXING", y);
			int top = y;
			for (int i = 0; i < Math.min(3, v.skillIcons.size()); i++)
			{
				BufferedImage si = v.skillIcons.get(i);
				if (si != null)
				{
					int w = SKILL;
					int hh = SKILL * si.getHeight() / Math.max(1, si.getWidth());
					g.drawImage(si, PAD + i * (SKILL + 2), top + 1 + (SKILL - hh) / 2, w, hh, null);
				}
			}
			y = lines(g, big, mainLines, GOLD, y, PAD + skillW);
			y = Math.max(y, top + (skillW > 0 ? SKILL + 2 : 0));
			g.setFont(FontManager.getRunescapeSmallFont());
			g.setColor(Color.WHITE);
			g.drawString(v.mainProgress, PAD, y + small.getAscent());
			y += small.getHeight();
			if (v.mainFraction >= 0)
			{
				y += 1;
				g.setColor(BAR_BG);
				g.fillRect(PAD, y, inner, 4);
				g.setColor(BAR);
				g.fillRect(PAD, y, (int) Math.round(inner * Math.min(1, v.mainFraction)), 4);
				y += 5;
			}
			for (int i = 0; i < v.icons.size(); i++)
			{
				BufferedImage img = v.icons.get(i);
				int x = PAD + (i % perRow) * (ICON + 2);
				int iy = y + (i / perRow) * (ICON + 2);
				if (img != null)
				{
					g.drawImage(img, x, iy, ICON, ICON * img.getHeight() / Math.max(1, img.getWidth()), null);
				}
			}
			y += iconRows * (ICON + 2);
		}
		if (v.category != null)
		{
			if (v.mainTitle != null)
			{
				y += 3;
				g.setColor(new Color(80, 80, 80));
				g.drawLine(PAD, y, WIDTH - PAD, y);
				y += 5;
			}
			y = header(g, small, v.more.isEmpty() ? "BONUS \u00b7 " + v.category.toUpperCase() : "BONUS \u00b7 " + bonusTitles.size() + " READY", y);
			for (int i = 0; i < bonusTitles.size(); i++)
			{
				y = lines(g, big, bonusTitles.get(i), GOLD, y + (i > 0 ? GAP : 0), PAD);
				g.setFont(FontManager.getRunescapeSmallFont());
				g.setColor(Color.WHITE);
				g.drawString(bonusProgress.get(i), PAD, y + small.getAscent());
				y += small.getHeight();
			}
			Color quiet = v.glowing() && v.glowStrength.fill > 0 ? Color.WHITE : MUTED;
			if (!soonLines.isEmpty())
			{
				y += GAP;
				g.setColor(quiet);
				for (String l : soonLines)
				{
					g.drawString(l, PAD, y + small.getAscent());
					y += small.getHeight();
				}
			}
			if (v.glowing())
			{
				g.setColor(quiet);
				g.drawString("Click to stop the glow", PAD, y + small.getAscent());
			}
		}
		return new Dimension(WIDTH, h);
	}

	/** Where the Activity alerts row is, inside the box, or null when it isn't drawn. */
	public Rectangle pillArea()
	{
		return pill;
	}

	/** "Activity alerts  [ON]": one click on the row flips it. */
	private int pillRow(Graphics2D g, FontMetrics small, boolean on, int y)
	{
		g.setFont(FontManager.getRunescapeSmallFont());
		int ph = small.getHeight() + 2;
		int pw = 30;
		int px = WIDTH - PAD - pw;
		g.setColor(on ? Color.WHITE : MUTED);
		g.drawString("Activity alerts", PAD, y + 1 + small.getAscent());
		g.setColor(on ? PILL_ON : PILL_OFF);
		g.fillRoundRect(px, y, pw, ph, ph, ph);
		g.setColor(on ? Color.WHITE : MUTED);
		String t = on ? "ON" : "OFF";
		g.drawString(t, px + (pw - small.stringWidth(t)) / 2, y + 1 + small.getAscent());
		pill = new Rectangle(0, y - 2, WIDTH, ph + 4);
		return y + ph + 4;
	}

	private static int header(Graphics2D g, FontMetrics small, String text, int y)
	{
		g.setFont(FontManager.getRunescapeSmallFont());
		g.setColor(ORANGE);
		g.drawString(text, PAD, y + small.getAscent());
		return y + small.getHeight();
	}

	private static int lines(Graphics2D g, FontMetrics big, List<String> lines, Color c, int y, int x)
	{
		g.setFont(FontManager.getRunescapeFont());
		g.setColor(c);
		for (String l : lines)
		{
			g.drawString(l, x, y + big.getAscent());
			y += big.getHeight();
		}
		return y;
	}

	private static Color blend(Color a, Color b, float t)
	{
		return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}

	static List<String> wrap(String text, FontMetrics fm, int width)
	{
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" "))
		{
			String next = line.length() == 0 ? word : line + " " + word;
			if (fm.stringWidth(next) > width && line.length() > 0)
			{
				out.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(next);
			}
		}
		if (line.length() > 0)
		{
			out.add(line.toString());
		}
		return out;
	}
}
