package com.randommaxing.bonus;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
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
	/**
	 * The Shift+right-click menu: one entry per target, each opening a submenu (filled in by the plugin's
	 * onMenuOpened from {@link BoxMenu}; objective entries are added there too). Both boxes list all of
	 * them, so either box can manage the other.
	 */
	public static final String[] MENU_GROUPS = BoxMenu.FIXED;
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
		/** Ids of the bonuses listed, in order (the one on show first): what the hover icons act on. */
		public List<String> ids = Collections.emptyList();
		/** Ids of those that can be marked complete by hand. */
		public java.util.Set<String> completable = Collections.emptySet();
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

	/** The three small icons that appear on an objective's title row while the mouse is over it. */
	public enum Quick
	{
		/** Clock: snooze for an hour. */
		SNOOZE("Snooze 1 hour"),
		/** Check: mark complete. */
		COMPLETE("Complete"),
		/** Ellipsis: every action for this objective. */
		MORE("More actions");

		public final String tooltip;

		Quick(String tooltip)
		{
			this.tooltip = tooltip;
		}
	}

	/** Where one hover icon was drawn (inside the box), and what it does. */
	public static final class IconHit
	{
		public final String id;
		public final Quick quick;
		final Rectangle area;

		IconHit(String id, Quick quick, Rectangle area)
		{
			this.id = id;
			this.quick = quick;
			this.area = area;
		}
	}

	private static final int QUICK = 13;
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
	/** The hover icons drawn last frame. Read by the plugin's mouse listener. */
	private volatile List<IconHit> icons = Collections.emptyList();
	/** Where the mouse is over the game (canvas pixels), or null. Set by the plugin. */
	private volatile Supplier<Point> mouse = () -> null;
	/** Told the tooltip text while the mouse is over a hover icon. Set by the plugin. */
	private volatile Consumer<String> tooltip = t -> { };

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

	public void setMouse(Supplier<Point> mouse)
	{
		this.mouse = mouse == null ? () -> null : mouse;
	}

	public void setTooltip(Consumer<String> tooltip)
	{
		this.tooltip = tooltip == null ? t -> { } : tooltip;
	}

	/** The hover icon under a point on the game canvas, or null. */
	public IconHit iconAt(Point canvas)
	{
		Rectangle at = getBounds();
		if (canvas == null || at == null)
		{
			return null;
		}
		for (IconHit h : icons)
		{
			if (new Rectangle(at.x + h.area.x, at.y + h.area.y, h.area.width, h.area.height).contains(canvas))
			{
				return h;
			}
		}
		return null;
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
		List<IconHit> hitsNow = new ArrayList<>();
		if (v == null || (v.mainTitle == null && v.category == null))
		{
			icons = Collections.emptyList();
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
				int blockTop = y + (i > 0 ? GAP : 0);
				y = lines(g, big, bonusTitles.get(i), GOLD, blockTop, PAD);
				g.setFont(FontManager.getRunescapeSmallFont());
				g.setColor(Color.WHITE);
				g.drawString(bonusProgress.get(i), PAD, y + small.getAscent());
				y += small.getHeight();
				if (i < v.ids.size() && hovering(blockTop, y))
				{
					quickIcons(g, v.ids.get(i), v.completable.contains(v.ids.get(i)), blockTop + 1, hitsNow);
				}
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
		// Published only once complete: the mouse listener reads it from another thread.
		icons = hitsNow;
		return new Dimension(WIDTH, h);
	}

	/** The mouse is over the box and between these two rows of it. */
	private boolean hovering(int top, int bottom)
	{
		Point m = mouse.get();
		Rectangle at = getBounds();
		if (m == null || at == null || at.width <= 0)
		{
			return false;
		}
		int x = m.x - at.x;
		int y = m.y - at.y;
		return x >= 0 && x < WIDTH && y >= top && y < bottom;
	}

	/** Clock, check and "..." at the right end of the title row; records where each is for clicks and tooltips. */
	private void quickIcons(Graphics2D g, String id, boolean completable, int top, List<IconHit> out)
	{
		List<Quick> shown = new ArrayList<>();
		shown.add(Quick.SNOOZE);
		if (completable)
		{
			shown.add(Quick.COMPLETE);
		}
		shown.add(Quick.MORE);
		int x = WIDTH - PAD - shown.size() * (QUICK + 2) + 2;
		Point m = mouse.get();
		Rectangle at = getBounds();
		for (Quick q : shown)
		{
			Rectangle r = new Rectangle(x, top, QUICK, QUICK);
			boolean over = m != null && at != null && r.contains(m.x - at.x, m.y - at.y);
			g.setColor(over ? new Color(110, 90, 50, 240) : new Color(20, 20, 20, 235));
			g.fillRoundRect(r.x, r.y, QUICK, QUICK, 4, 4);
			g.setColor(over ? Color.WHITE : GOLD);
			g.setStroke(new BasicStroke(1.2f));
			int cx = r.x + QUICK / 2;
			int cy = r.y + QUICK / 2;
			switch (q)
			{
				case SNOOZE:
					g.drawOval(r.x + 2, r.y + 2, QUICK - 5, QUICK - 5);
					g.drawLine(cx, cy, cx, cy - 3);
					g.drawLine(cx, cy, cx + 2, cy);
					break;
				case COMPLETE:
					g.drawLine(r.x + 3, cy, cx - 1, r.y + QUICK - 4);
					g.drawLine(cx - 1, r.y + QUICK - 4, r.x + QUICK - 3, r.y + 3);
					break;
				default:
					g.fillRect(r.x + 2, cy, 2, 2);
					g.fillRect(cx - 1, cy, 2, 2);
					g.fillRect(r.x + QUICK - 4, cy, 2, 2);
					break;
			}
			if (over)
			{
				tooltip.accept(q.tooltip);
			}
			out.add(new IconHit(id, q, r));
			x += QUICK + 2;
		}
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
