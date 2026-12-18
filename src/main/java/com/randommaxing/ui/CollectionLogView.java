package com.randommaxing.ui;

import com.randommaxing.clog.LogCategory;
import com.randommaxing.clog.LogCounts;
import com.randommaxing.clog.LogEntry;
import com.randommaxing.clog.LogPage;
import com.randommaxing.clog.LogState;
import com.randommaxing.clog.LogTracker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.IntFunction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;

/** Log tab: Collection Log dashboard. */
final class CollectionLogView extends JPanel
{
	private static final int TEXT_WIDTH = 148;
	private final LogActions actions;
	private final IntFunction<? extends BufferedImage> itemIcons;

	CollectionLogView(LogActions actions, IntFunction<? extends BufferedImage> itemIcons)
	{
		this.actions = actions;
		this.itemIcons = itemIcons;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
	}

	void update(PanelSnapshot snap)
	{
		removeAll();
		LogPanelData d = snap.log;
		if (!snap.loggedIn)
		{
			add(text("Log in to see your Collection Log.", UiKit.TEXT));
		}
		else if (d == null || !d.enabled)
		{
			add(text("Collection Log tracking is off. Turn it on in Settings \u2192 Random Maxing \u2192 Collection Log.", UiKit.TEXT));
		}
		else
		{
			build(d);
		}
		revalidate();
		repaint();
	}

	private void build(LogPanelData d)
	{
		LogState st = d.state;
		LogCounts c = st.getCounts();
		add(UiKit.sectionHeader("Collection Log"));
		JPanel card = card();
		if (!c.isReady())
		{
			card.add(text("Waiting for the game to send your log totals\u2026", UiKit.MUTED));
		}
		else
		{
			card.add(bar(c.getTotal(), c.getMax()));
			card.add(row("Unique items", String.format("%,d / %,d", c.getTotal(), c.getMax())));
			card.add(row("New this journey", String.valueOf(st.getNewThisJourney())));
			card.add(row("Via objectives", String.valueOf(st.getEntriesViaObjectives())));
			card.add(row("Objectives completed", String.valueOf(st.getCompletedObjectives())));
		}
		if (d.structure != null)
		{
			if (d.fullSyncArmed)
			{
				card.add(text("Now click through your Collection Log pages in game.", UiKit.GOLD));
			}
			else
			{
				JButton sync = UiKit.button("Sync entire log");
				sync.setToolTipText("Records every item in your Collection Log: open the log in game and click through its pages, or click WikiSync");
				sync.addActionListener(e -> actions.fullSync());
				card.add(UiKit.buttonRow(sync));
			}
		}
		add(card);

		// The CLog Based Skilling goal is the main objective and lives on Home; don't repeat it here.
		boolean skillClogGoal = d.state != null && d.state.getCurrent() != null
			&& d.state.getCurrent().getType() == com.randommaxing.clog.LogObjectiveType.SKILL_CLOG;
		if (!skillClogGoal)
		{
			add(UiKit.sectionHeader("Objective \u00B7 " + d.mode));
			add(ObjectiveView.logCard(d, actions, true));
		}

		if (c.isReady())
		{
			add(UiKit.sectionHeader("Tabs"));
			JPanel tabs = card();
			for (LogCategory cat : LogCategory.values())
			{
				tabs.add(row(cat.getDisplayName(), String.format("%,d / %,d", c.get(cat), c.getMax(cat))));
				tabs.add(bar(c.get(cat), c.getMax(cat)));
			}
			add(tabs);
		}

		add(UiKit.sectionHeader("Item sync"));
		JPanel sync = card();
		if (d.structure == null)
		{
			sync.add(text("Reading the log's pages from the game cache\u2026", UiKit.MUTED));
		}
		else
		{
			int synced = 0;
			for (LogPage p : d.structure.getPages())
			{
				synced += LogTracker.isSynced(st, p) ? 1 : 0;
			}
			sync.add(row("Pages synced", synced + " / " + d.structure.getPages().size()));
			sync.add(row("Items confirmed", String.format("%,d", st.getObtained().size())));
			sync.add(text("Open a Collection Log page in game to sync it.", UiKit.MUTED));
			if (d.newItemOption == 0)
			{
				sync.add(text("Your game's 'New addition notification' setting looks off, so new entries can't be detected live.", UiKit.GOLD));
			}
		}
		add(sync);

		add(UiKit.sectionHeader("Recent entries"));
		add(entries(st.getRecent(), "No new entries detected yet."));
		if (!st.getSeen().isEmpty())
		{
			add(UiKit.sectionHeader("Picked up, not confirmed"));
			add(entries(st.getSeen(), ""));
		}
		JButton reset = UiKit.danger("Reset Collection Log tracking");
		reset.addActionListener(e -> actions.reset());
		add(UiKit.buttonRow(reset));
	}

	private JPanel entries(List<LogEntry> list, String empty)
	{
		JPanel card = card();
		if (list.isEmpty())
		{
			card.add(text(empty, UiKit.MUTED));
		}
		for (int i = list.size() - 1; i >= 0 && i >= list.size() - 10; i--)
		{
			LogEntry e = list.get(i);
			JLabel l = UiKit.label(UiKit.wrap(e.getName() + (e.getPage() == null ? "" : " \u00B7 " + e.getPage()), TEXT_WIDTH - 40),
				FontManager.getRunescapeFont(), Color.WHITE);
			BufferedImage img = itemIcons.apply(e.getItemId());
			if (img != null)
			{
				l.setIcon(new ImageIcon(img));
				if (img instanceof AsyncBufferedImage)
				{
					((AsyncBufferedImage) img).addTo(l);
				}
			}
			UiKit.stretch(l);
			card.add(l);
		}
		return card;
	}

	static JPanel card()
	{
		// Height follows the contents (a fixed maximum set while empty clipped cards to one line).
		JPanel card = new JPanel()
		{
			@Override
			public java.awt.Dimension getMaximumSize()
			{
				return new java.awt.Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(UiKit.card().getBorder());
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setAlignmentX(0f);
		return card;
	}

	static JLabel text(String t, Color color)
	{
		JLabel l = UiKit.label(UiKit.wrap(t, TEXT_WIDTH), FontManager.getRunescapeFont(), color);
		UiKit.stretch(l);
		return l;
	}

	static JPanel row(String k, String v)
	{
		JPanel r = new JPanel(new BorderLayout());
		r.setOpaque(false);
		r.add(UiKit.label(k, FontManager.getRunescapeFont(), UiKit.TEXT), BorderLayout.WEST);
		r.add(UiKit.label(v, FontManager.getRunescapeFont(), Color.WHITE), BorderLayout.EAST);
		r.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		UiKit.stretch(r);
		return r;
	}

	static JPanel bar(long have, long max)
	{
		JPanel w = new JPanel(new BorderLayout());
		w.setOpaque(false);
		w.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		w.add(UiKit.bar(have, Math.max(1, max), UiKit.COMPLETE, 10));
		UiKit.stretch(w);
		return w;
	}
}
