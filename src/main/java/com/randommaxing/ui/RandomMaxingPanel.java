package com.randommaxing.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;

/** Sidebar panel: title and tabs (Home / Paths / Log / Stats / Settings). Updated only via {@link #update}. */
public class RandomMaxingPanel extends PluginPanel
{
	private final ObjectiveView objectiveView;
	private final StatsView statsView;
	private final SettingsView settingsView;
	private final Runnable onShowSettings;
	private final PathwaysView pathwaysView;
	private final CollectionLogView logView;
	private final JLabel subtitle;

	public RandomMaxingPanel(SkillIconManager iconManager, Runnable onNext, Runnable onReroll, Runnable onReset,
		java.util.function.BiConsumer<String, com.randommaxing.pathway.SwitchMode> onSwitch)
	{
		this(iconManager, onNext, onReroll, onReset, onSwitch, LogActions.NONE, id -> null);
	}

	public RandomMaxingPanel(SkillIconManager iconManager, Runnable onNext, Runnable onReroll, Runnable onReset,
		java.util.function.BiConsumer<String, com.randommaxing.pathway.SwitchMode> onSwitch, LogActions logActions,
		java.util.function.IntFunction<? extends java.awt.image.BufferedImage> itemIcons)
	{
		super(false);
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));

		SkillIcons icons = new SkillIcons(iconManager);
		objectiveView = new ObjectiveView(icons, onNext, onReroll, logActions, itemIcons);
		logView = new CollectionLogView(logActions, itemIcons);
		statsView = new StatsView(icons);
		settingsView = new SettingsView(onReset);
		pathwaysView = new PathwaysView(onSwitch);

		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		JLabel title = UiKit.label("RANDOM MAXING", FontManager.getRunescapeBoldFont().deriveFont(18f), UiKit.ACTIVE);
		header.add(title, BorderLayout.NORTH);
		subtitle = UiKit.small("Not logged in");
		subtitle.setForeground(UiKit.MUTED);
		header.add(subtitle, BorderLayout.SOUTH);
		header.setBorder(BorderFactory.createEmptyBorder(0, 2, 8, 0));

		JPanel display = new JPanel(new BorderLayout());
		display.setOpaque(false);
		MaterialTabGroup tabs = new MaterialTabGroup(display);
		tabs.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
		// The tabs don't fit the default flow layout at sidebar width; use one row.
		tabs.setLayout(new TabRow());
		MaterialTab objectiveTab = tab("Home", tabs, scroll(objectiveView));
		tabs.addTab(objectiveTab);
		MaterialTab pathsTab = tab("Paths", tabs, scroll(pathwaysView));
		tabs.addTab(pathsTab);
		objectiveView.setOnShowPaths(() -> tabs.select(pathsTab));
		tabs.addTab(tab("Log", tabs, scroll(logView)));
		tabs.addTab(tab("Stats", tabs, scroll(statsView)));
		MaterialTab settingsTab = tab("Settings", tabs, scroll(settingsView));
		tabs.addTab(settingsTab);
		onShowSettings = () -> tabs.select(settingsTab);
		tabs.select(objectiveTab);

		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(header, BorderLayout.NORTH);
		top.add(tabs, BorderLayout.SOUTH);

		add(top, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);
		update(PanelSnapshot.loggedOut());
	}

	/** Switches to the Settings tab. */
	public void showSettings()
	{
		onShowSettings.run();
	}

	/** One row across the panel: each tab gets its label's width plus an equal share of what's left. */
	private static final class TabRow extends java.awt.GridLayout
	{
		TabRow()
		{
			super(1, 0, 0, 0);
		}

		@Override
		public void layoutContainer(java.awt.Container parent)
		{
			java.awt.Insets in = parent.getInsets();
			int n = parent.getComponentCount();
			int width = parent.getWidth() - in.left - in.right;
			int wanted = 0;
			for (java.awt.Component c : parent.getComponents())
			{
				wanted += c.getPreferredSize().width;
			}
			int x = 0;
			int used = 0;
			for (int i = 0; i < n; i++)
			{
				java.awt.Component c = parent.getComponent(i);
				used += c.getPreferredSize().width;
				int right = used + (width - wanted) * (i + 1) / n;
				c.setBounds(in.left + x, in.top, right - x, parent.getHeight() - in.top - in.bottom);
				x = right;
			}
		}
	}

	/** Five tabs share ~225px: the small font keeps every label whole. */
	private static MaterialTab tab(String name, MaterialTabGroup group, JComponent content)
	{
		MaterialTab t = new MaterialTab(name, group, content)
		{
			@Override
			public void setBorder(javax.swing.border.Border border)
			{
				// RuneLite pads each tab 10px a side; keep its underline, drop most of the side padding.
				if (border instanceof javax.swing.border.CompoundBorder)
				{
					javax.swing.border.CompoundBorder c = (javax.swing.border.CompoundBorder) border;
					java.awt.Insets in = c.getInsideBorder() == null ? new java.awt.Insets(5, 0, 4, 0) : c.getInsideBorder().getBorderInsets(this);
					border = BorderFactory.createCompoundBorder(c.getOutsideBorder(), BorderFactory.createEmptyBorder(in.top, 1, in.bottom, 1));
				}
				else if (border instanceof javax.swing.border.EmptyBorder)
				{
					java.awt.Insets in = border.getBorderInsets(this);
					border = BorderFactory.createEmptyBorder(in.top, 1, in.bottom, 1);
				}
				super.setBorder(border);
			}
		};
		t.setFont(FontManager.getRunescapeFont());
		t.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
		return t;
	}

	private static JScrollPane scroll(JComponent content)
	{
		// Wrap so BoxLayout children keep their natural height instead of stretching.
		// Scrollable that tracks the viewport width: content is always laid out at the sidebar's
		// width, so one long line can never widen the panel and cut off the right-hand values.
		JPanel holder = new TrackWidthPanel();
		holder.setOpaque(false);
		holder.add(content, BorderLayout.NORTH);
		JScrollPane sp = new JScrollPane(holder);
		sp.setBorder(null);
		sp.setOpaque(false);
		sp.getViewport().setOpaque(false);
		sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		sp.getVerticalScrollBar().setUnitIncrement(16);
		sp.getVerticalScrollBar().setPreferredSize(new java.awt.Dimension(6, 0));
		sp.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
		return sp;
	}

	/** Must be called on the Swing thread. */
	public void update(PanelSnapshot snap)
	{
		if (!snap.loggedIn)
		{
			subtitle.setText("Not logged in");
		}
		else
		{
			int done = snap.state.getTotalCompleted();
			subtitle.setText(snap.maxed ? "Maxed!" : done + " objective" + (done == 1 ? "" : "s") + " completed");
		}
		objectiveView.update(snap);
		statsView.update(snap);
		settingsView.update(snap);
		pathwaysView.update(snap);
		logView.update(snap);
	}

	/** 16x16 die icon for the sidebar button, drawn in code so no image file is needed. */
	public static BufferedImage createNavIcon()
	{
		return createIcon(16);
	}

	/**
	 * The icon at any size (16 for the sidebar, 48 for the Plugin Hub listing): a gold 3D die with a
	 * red pip on top and a white sparkle. Drawn on a 32-unit grid and scaled.
	 */
	public static BufferedImage createIcon(int size)
	{
		final Color out = new Color(28, 22, 16);
		final Color goldHi = new Color(255, 226, 120);
		final Color gold = new Color(240, 180, 40);
		final Color goldDk = new Color(176, 112, 20);
		final Color pip = new Color(40, 26, 12);
		final Color red = new Color(214, 54, 40);

		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.scale(size / 32.0, size / 32.0);

		java.awt.geom.Path2D top = poly(16, 2.5, 29, 9.5, 16, 16.5, 3, 9.5);
		java.awt.geom.Path2D left = poly(3, 9.5, 16, 16.5, 16, 30, 3, 23);
		java.awt.geom.Path2D right = poly(29, 9.5, 16, 16.5, 16, 30, 29, 23);
		g.setPaint(new java.awt.GradientPaint(16, 3, goldHi, 16, 16, gold));
		g.fill(top);
		g.setColor(gold);
		g.fill(left);
		g.setColor(goldDk);
		g.fill(right);

		// Pips: 1 on top (red), 2 on the left face, 3 on the right face.
		g.setColor(red);
		g.fill(new java.awt.geom.Ellipse2D.Double(16 - 3.2, 9.5 - 1.9, 6.4, 3.8));
		g.setColor(pip);
		facePip(g, 6.5, 14.5, 0.54);
		facePip(g, 12.5, 24, 0.54);
		facePip(g, 25.5, 14.5, -0.54);
		facePip(g, 22.5, 19.5, -0.54);
		facePip(g, 19.5, 24.5, -0.54);

		g.setColor(out);
		g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(poly(16, 2.5, 29, 9.5, 29, 23, 16, 30, 3, 23, 3, 9.5));
		g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(new java.awt.geom.Line2D.Double(3, 9.5, 16, 16.5));
		g.draw(new java.awt.geom.Line2D.Double(29, 9.5, 16, 16.5));
		g.draw(new java.awt.geom.Line2D.Double(16, 16.5, 16, 30));

		// Sparkle: the "maxing" part.
		java.awt.geom.Path2D star = new java.awt.geom.Path2D.Double();
		for (int i = 0; i < 8; i++)
		{
			double a = Math.PI / 4 * i - Math.PI / 2;
			double r = i % 2 == 0 ? 4.2 : 4.2 * 0.32;
			double x = 27 + Math.cos(a) * r;
			double y = 4.5 + Math.sin(a) * r;
			if (i == 0)
			{
				star.moveTo(x, y);
			}
			else
			{
				star.lineTo(x, y);
			}
		}
		star.closePath();
		g.setColor(out);
		g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(star);
		g.setColor(Color.WHITE);
		g.fill(star);
		g.dispose();
		return img;
	}

	private static java.awt.geom.Path2D poly(double... xy)
	{
		java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
		p.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2)
		{
			p.lineTo(xy[i], xy[i + 1]);
		}
		p.closePath();
		return p;
	}

	/** A round pip on a side face of the die (sheared to sit on the face). */
	private static void facePip(Graphics2D g, double x, double y, double shear)
	{
		java.awt.geom.AffineTransform t = g.getTransform();
		g.translate(x, y);
		g.shear(0, shear);
		g.fill(new java.awt.geom.Ellipse2D.Double(-1.7, -1.7, 3.4, 3.4));
		g.setTransform(t);
	}

	public void setPathSetupHandler(java.util.function.Consumer<PathSetup> onSetup)
	{
		pathwaysView.setOnSetup(onSetup);
	}

	/** Options edited on the Paths tab (config key, value). */
	public void setPathOptionHandler(java.util.function.BiConsumer<String, Object> onOption)
	{
		pathwaysView.setOnOption(onOption);
	}

	public void setFirstRunHandler(java.util.function.Consumer<FirstRun> onStart)
	{
		objectiveView.setOnFirstRun(onStart);
	}

	/** "Include my 99s" on the CLog Based Skilling completion card. */
	public void setIncludeClogMaxed(Runnable r)
	{
		objectiveView.setOnIncludeClogMaxed(r);
	}

	public void setFullReset(Runnable r)
	{
		settingsView.setOnFullReset(r);
	}

	/** Settings and run timers changed on the Settings tab. */
	public void setSettingsActions(SettingsActions a)
	{
		settingsView.setActions(a);
	}

	/** "Start tracking now" on the bonus card. */
	public void setStartRuns(Runnable r)
	{
		objectiveView.setStartRuns(r);
	}

	/** "How many do you do per run?" on a run card. */
	public void setPatchCountAction(java.util.function.BiConsumer<com.randommaxing.bonus.RunType, Integer> c)
	{
		objectiveView.setPatchCountAction(c);
	}

	public void setRunDoneAction(java.util.function.BiConsumer<String, com.randommaxing.bonus.RunType> action)
	{
		objectiveView.setOnRunDone(action);
	}

	/** Right-click a clog to make it optional or required. */
	public void setOptionalAction(java.util.function.BiConsumer<Integer, Boolean> onOptional)
	{
		objectiveView.setOptionalAction(onOptional);
	}

	/** Click a missing clog in the skill list to hunt it. */
	public void setHuntAction(java.util.function.IntConsumer onHunt)
	{
		objectiveView.setHuntAction(onHunt);
	}

	/** The Home tab's "Show XP box" / "Show bonus box" buttons (true = the bonus box). */
	public void setShowBox(java.util.function.Consumer<Boolean> c)
	{
		objectiveView.setShowBox(c);
	}

	/** Snooze / ignore buttons on the bonus objective card (ignores are confirmed first). */
	public void setBonusAction(java.util.function.BiConsumer<com.randommaxing.bonus.BonusAction, String> onAction)
	{
		objectiveView.setBonusAction(onAction);
	}

	private static final class TrackWidthPanel extends JPanel implements javax.swing.Scrollable
	{
		TrackWidthPanel()
		{
			super(new BorderLayout());
		}

		@Override
		public java.awt.Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(java.awt.Rectangle visible, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(java.awt.Rectangle visible, int orientation, int direction)
		{
			return visible.height;
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}
	}
}
