package com.randommaxing.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.text.DecimalFormat;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.Border;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.components.ProgressBar;

/** Small shared builders so the three tabs look consistent. */
final class UiKit
{
	static final Color GOLD = new Color(255, 200, 40);
	/** Secondary text (hints, headers): light enough to read on the dark cards. */
	static final Color MUTED = new Color(205, 205, 205);
	/** Body text in small font. */
	static final Color TEXT = new Color(220, 220, 220);
	/** Every button uses this one color, so they stand out from cards and labels. */
	static final Color BUTTON = new Color(34, 116, 196);
	static final Color BUTTON_HOVER = new Color(58, 142, 222);
	static final Color DANGER = new Color(160, 45, 45);
	static final Color COMPLETE = ColorScheme.PROGRESS_COMPLETE_COLOR;
	/** Accent for borders and small labels: a lighter orange that stays readable on dark cards. */
	static final Color ACTIVE = new Color(255, 165, 50);
	private static final DecimalFormat PERCENT = new DecimalFormat("0.0'%'");

	private UiKit()
	{
	}

	/** Round pathway badge (glyph on the pathway's color); Random Roll gets the die. */
	static JComponent badge(com.randommaxing.pathway.PathwayId id, int size)
	{
		JComponent c = new JComponent()
		{
			@Override
			protected void paintComponent(java.awt.Graphics g0)
			{
				java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
				g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
				g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				if (id == null)
				{
					java.awt.image.BufferedImage die = RandomMaxingPanel.createNavIcon();
					g.drawImage(die, (getWidth() - size) / 2, (getHeight() - size) / 2, size, size, null);
				}
				else
				{
					g.setColor(id.getColor());
					g.fillOval(0, (getHeight() - size) / 2, size - 1, size - 1);
					g.setColor(Color.WHITE);
					Font f = new Font(Font.DIALOG, Font.BOLD, Math.max(9, size * 11 / 20));
					g.setFont(f);
					java.awt.FontMetrics fm = g.getFontMetrics();
					String t = id.getBadge();
					g.drawString(t, (size - fm.stringWidth(t)) / 2, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
				}
				g.dispose();
			}
		};
		c.setPreferredSize(new Dimension(size, size));
		c.setMinimumSize(new Dimension(size, size));
		return c;
	}

	static JLabel label(String text, Font font, Color color)
	{
		JLabel l = new JLabel(text);
		l.setFont(font);
		l.setForeground(color);
		return l;
	}

	static JLabel small(String text)
	{
		return label(text, FontManager.getRunescapeFont(), TEXT);
	}

	static JLabel bold(String text, Color color)
	{
		return label(text, FontManager.getRunescapeBoldFont(), color);
	}

	static JLabel sectionHeader(String text)
	{
		JLabel l = label(text.toUpperCase(), FontManager.getRunescapeSmallFont(), new Color(235, 235, 235));
		l.setBorder(BorderFactory.createEmptyBorder(16, 2, 6, 0));
		return l;
	}

	static Border cardPadding()
	{
		return BorderFactory.createEmptyBorder(10, 10, 10, 10);
	}

	static JPanel card()
	{
		JPanel p = new JPanel();
		p.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		p.setBorder(cardPadding());
		return p;
	}

	static ProgressBar bar(long value, long max, Color color, int height)
	{
		ProgressBar bar = new ProgressBar();
		// ProgressBar computes value * 100 in int math, which overflows past ~21M. Scale so the
		// maximum stays at or below 1,000,000.
		long scale = Math.max(1, (max + 999_999) / 1_000_000);
		bar.setMaximumValue((int) Math.max(1, max / scale));
		long clamped = Math.min(max, Math.max(0, value));
		bar.setValue((int) (clamped / scale));
		bar.setForeground(color);
		bar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		bar.setPreferredSize(new Dimension(0, height));
		return bar;
	}

	/** The standard button: bright blue with white text, lighter on hover, dimmed when disabled. */
	static JButton button(String text)
	{
		return styled(text, BUTTON, BUTTON_HOVER);
	}

	/** Red, for resets. */
	static JButton danger(String text)
	{
		return styled(text, DANGER, DANGER.brighter());
	}

	private static JButton styled(String text, Color base, Color hover)
	{
		JButton b = new JButton(text);
		b.setFont(FontManager.getRunescapeFont());
		b.setFocusPainted(false);
		b.setOpaque(true);
		b.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(base.brighter(), 1),
			BorderFactory.createEmptyBorder(5, 8, 5, 8)));
		Runnable paint = () ->
		{
			boolean on = b.isEnabled();
			b.setBackground(!on ? ColorScheme.DARK_GRAY_COLOR : b.getModel().isRollover() ? hover : base);
			b.setForeground(on ? Color.WHITE : MUTED);
		};
		b.getModel().addChangeListener(e -> paint.run());
		b.addPropertyChangeListener("enabled", e -> paint.run());
		paint.run();
		return b;
	}

	/** Wrapping text, left-aligned and stretched to the card width. */
	static JComponent wrapped(String text, Font font, Color color, int width)
	{
		return fill(label(wrap(text, width), font, color));
	}

	/** Orange small-caps heading inside a card. */
	static JComponent subHeader(String text)
	{
		// White text over a thin orange rule: readable, and still marks a new part of the card.
		JLabel l = label(text.toUpperCase(), FontManager.getRunescapeSmallFont(), Color.WHITE);
		l.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createEmptyBorder(12, 0, 4, 0),
			BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 1, 0, ACTIVE),
				BorderFactory.createEmptyBorder(0, 0, 3, 0))));
		return fill(l);
	}

	/** Wraps a component so BoxLayout stretches it to full width, aligned left. */
	static JComponent fill(JComponent c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.CENTER);
		p.setAlignmentX(0f);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
		return p;
	}

	/** A smaller button (small font, less padding) for rows of secondary actions. */
	static JButton smallButton(String text)
	{
		JButton b = button(text);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(BUTTON.brighter(), 1),
			BorderFactory.createEmptyBorder(2, 4, 2, 4)));
		return b;
	}

	/** Buttons side by side, sharing the width, with a little space above. */
	static JComponent buttonsRow(JButton... buttons)
	{
		JPanel p = new JPanel(new java.awt.GridLayout(1, buttons.length, 4, 0));
		p.setOpaque(false);
		p.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		for (JButton b : buttons)
		{
			p.add(b);
		}
		p.setAlignmentX(0f);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
		return p;
	}

	/** A full-width button with space above it. */
	static JComponent buttonRow(JButton b)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		p.add(b, BorderLayout.CENTER);
		p.setAlignmentX(0f);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
		return p;
	}

	static javax.swing.JCheckBox check(String text, boolean on)
	{
		javax.swing.JCheckBox c = new javax.swing.JCheckBox(text, on);
		c.setOpaque(false);
		c.setFont(FontManager.getRunescapeFont());
		c.setForeground(Color.WHITE);
		c.setFocusPainted(false);
		c.setIcon(new CheckIcon(false, false));
		c.setSelectedIcon(new CheckIcon(true, false));
		c.setRolloverIcon(new CheckIcon(false, true));
		c.setRolloverSelectedIcon(new CheckIcon(true, true));
		// Disabled = locked by another choice: grey, but still clearly ticked or not.
		c.setDisabledIcon(new CheckIcon(false, false, true));
		c.setDisabledSelectedIcon(new CheckIcon(true, false, true));
		c.setIconTextGap(7);
		c.setVerticalTextPosition(javax.swing.SwingConstants.TOP);
		c.setVerticalAlignment(javax.swing.SwingConstants.TOP);
		return c;
	}

	/** A checkbox that's easy to see on the dark panel: light outlined box, blue with a white tick when on. */
	private static final class CheckIcon implements javax.swing.Icon
	{
		private static final int SIZE = 14;
		private final boolean on;
		private final boolean hover;
		private final boolean locked;

		CheckIcon(boolean on, boolean hover)
		{
			this(on, hover, false);
		}

		CheckIcon(boolean on, boolean hover, boolean locked)
		{
			this.on = on;
			this.hover = hover;
			this.locked = locked;
		}

		@Override
		public void paintIcon(java.awt.Component c, java.awt.Graphics g0, int x, int y)
		{
			java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			y += 1;
			if (on)
			{
				g.setColor(locked ? new Color(105, 105, 105) : hover ? BUTTON_HOVER : BUTTON);
				g.fillRoundRect(x, y, SIZE, SIZE, 4, 4);
				g.setColor(locked ? new Color(225, 225, 225) : Color.WHITE);
				g.setStroke(new java.awt.BasicStroke(2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
				g.drawPolyline(new int[]{x + 3, x + 6, x + 11}, new int[]{y + 7, y + 10, y + 4}, 3);
			}
			else
			{
				g.setColor(new Color(22, 22, 22));
				g.fillRoundRect(x, y, SIZE, SIZE, 4, 4);
				g.setColor(locked ? new Color(110, 110, 110) : hover ? Color.WHITE : new Color(200, 200, 200));
				g.setStroke(new java.awt.BasicStroke(1.5f));
				g.drawRoundRect(x + 1, y + 1, SIZE - 2, SIZE - 2, 4, 4);
			}
			g.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return SIZE;
		}

		@Override
		public int getIconHeight()
		{
			return SIZE + 2;
		}
	}

	/** One entry of the pathway dropdown: a heading (id unused) or a choice (id null = Random Roll). */
	private static final class PathChoice
	{
		final boolean heading;
		final String id;
		final String text;

		PathChoice(boolean heading, String id, String text)
		{
			this.heading = heading;
			this.id = id;
			this.text = text;
		}

		@Override
		public String toString()
		{
			return text;
		}
	}

	/**
	 * Pathway dropdown grouped as "Recommended" (Random Roll, CLog Based Skilling, Harmonized)
	 * and "Other modes". Headings can't be selected.
	 */
	static final String RANDOM_ROLL_SUMMARY = "A random amount of XP (50k-250k by default, less for low-level skills) in a random skill that isn't 99. The original mode.";

	/** One-line description of a mode (id null = Random Roll). */
	static String modeSummary(String id)
	{
		if (id == null)
		{
			return RANDOM_ROLL_SUMMARY;
		}
		try
		{
			return com.randommaxing.pathway.PathwayId.valueOf(id).getSummary();
		}
		catch (IllegalArgumentException e)
		{
			return "";
		}
	}

	/** Hover text for a mode: the one-liner in bold, then how it works. */
	static String modeTooltip(String id)
	{
		String more = RANDOM_ROLL_SUMMARY;
		if (id != null)
		{
			try
			{
				more = com.randommaxing.pathway.PathwayId.valueOf(id).getHowItWorks();
			}
			catch (IllegalArgumentException e)
			{
				more = "";
			}
		}
		return tooltip(id == null ? "Random Roll (classic)" : modeSummary(id), more);
	}

	/** A readable, wrapped tooltip: bold first line, then the detail. */
	static String tooltip(String head, String body)
	{
		return "<html><div style='width:230px'><b>" + escape(head) + "</b><br>" + escape(body) + "</div></html>";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	static javax.swing.JComboBox<PathChoice> pathwayCombo(String selected, java.util.function.Consumer<String> onPick)
	{
		javax.swing.JComboBox<PathChoice> c = new javax.swing.JComboBox<>();
		c.addItem(new PathChoice(true, null, "Recommended"));
		c.addItem(new PathChoice(false, null, "Random Roll (classic)"));
		for (com.randommaxing.pathway.PathwayId id : com.randommaxing.pathway.PathwayId.recommended())
		{
			c.addItem(new PathChoice(false, id.name(), id.getDisplayName()));
		}
		c.addItem(new PathChoice(true, null, "Other modes"));
		for (com.randommaxing.pathway.PathwayId id : com.randommaxing.pathway.PathwayId.others())
		{
			c.addItem(new PathChoice(false, id.name(), id.getDisplayName()));
		}
		for (int i = 0; i < c.getItemCount(); i++)
		{
			PathChoice p = c.getItemAt(i);
			if (!p.heading && java.util.Objects.equals(p.id, selected))
			{
				c.setSelectedIndex(i);
				break;
			}
		}
		styleCombo(c);
		PathChoice first = (PathChoice) c.getSelectedItem();
		c.setToolTipText(first == null || first.heading ? null : modeTooltip(first.id));
		javax.swing.ListCellRenderer<? super PathChoice> base = c.getRenderer();
		c.setRenderer((list, value, index, isSelected, hasFocus) ->
		{
			boolean heading = value != null && value.heading;
			java.awt.Component comp = base.getListCellRendererComponent(list, value, index, isSelected && !heading, hasFocus && !heading);
			if (comp instanceof JLabel)
			{
				JLabel l = (JLabel) comp;
				if (heading)
				{
					l.setText(value.text.toUpperCase());
					l.setFont(FontManager.getRunescapeSmallFont());
					l.setForeground(ACTIVE);
					l.setBorder(BorderFactory.createEmptyBorder(6, 4, 2, 4));
				}
				else
				{
					l.setFont(FontManager.getRunescapeFont());
					l.setBorder(BorderFactory.createEmptyBorder(2, index < 0 ? 4 : 14, 2, 4));
				}
				l.setToolTipText(heading || value == null ? null : modeTooltip(value.id));
			}
			return comp;
		});
		final int[] last = {c.getSelectedIndex()};
		c.addActionListener(e ->
		{
			PathChoice p = (PathChoice) c.getSelectedItem();
			if (p == null || p.heading)
			{
				c.setSelectedIndex(last[0]);
				return;
			}
			last[0] = c.getSelectedIndex();
			c.setToolTipText(modeTooltip(p.id));
			onPick.accept(p.id);
		});
		return c;
	}

	/** Log mode dropdown: hover a choice to see what it does. */
	static javax.swing.JComboBox<com.randommaxing.clog.LogMode> logModeCombo(com.randommaxing.clog.LogMode selected,
		java.util.function.Consumer<com.randommaxing.clog.LogMode> onPick)
	{
		javax.swing.JComboBox<com.randommaxing.clog.LogMode> c = new javax.swing.JComboBox<>(com.randommaxing.clog.LogMode.values());
		c.setSelectedItem(selected);
		styleCombo(c);
		c.setToolTipText(tooltip(selected.toString(), selected.getDescription()));
		javax.swing.ListCellRenderer<? super com.randommaxing.clog.LogMode> base = c.getRenderer();
		c.setRenderer((list, value, index, isSelected, hasFocus) ->
		{
			java.awt.Component comp = base.getListCellRendererComponent(list, value, index, isSelected, hasFocus);
			if (comp instanceof JLabel && value != null)
			{
				((JLabel) comp).setToolTipText(tooltip(value.toString(), value.getDescription()));
			}
			return comp;
		});
		c.addActionListener(e ->
		{
			com.randommaxing.clog.LogMode m = (com.randommaxing.clog.LogMode) c.getSelectedItem();
			if (m != null)
			{
				c.setToolTipText(tooltip(m.toString(), m.getDescription()));
				onPick.accept(m);
			}
		});
		return c;
	}

	/** Dropdown styled like RuneLite's own: dark box, white text. */
	static void styleCombo(javax.swing.JComboBox<?> c)
	{
		c.setFont(FontManager.getRunescapeFont());
		c.setBackground(ColorScheme.DARK_GRAY_COLOR);
		c.setForeground(Color.WHITE);
		c.setFocusable(false);
	}

	/** A "label ......... value" row. */
	static JPanel statRow(String name, String value, Color valueColor)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		row.add(small(name), BorderLayout.WEST);
		JLabel v = label(value, FontManager.getRunescapeFont(), valueColor);
		v.setHorizontalAlignment(SwingConstants.RIGHT);
		row.add(v, BorderLayout.EAST);
		return row;
	}

	static String percent(double fraction)
	{
		return PERCENT.format(Math.max(0, Math.min(1, fraction)) * 100);
	}

	static String num(long n)
	{
		return String.format("%,d", n);
	}

	/** 1,234,567 -> "1.23M", 45,600 -> "45.6K". */
	static String shortNum(long n)
	{
		if (n >= 1_000_000)
		{
			return new DecimalFormat("0.##").format(n / 1_000_000.0) + "M";
		}
		if (n >= 10_000)
		{
			return new DecimalFormat("0.#").format(n / 1_000.0) + "K";
		}
		return num(n);
	}

	/** "12.7M", "45.6K": one decimal, for tight table columns. */
	static String compactNum(long n)
	{
		if (n >= 1_000_000)
		{
			return new DecimalFormat("0.0").format(n / 1_000_000.0) + "M";
		}
		if (n >= 10_000)
		{
			return (n / 1_000) + "K";
		}
		return num(n);
	}

	/** HTML that wraps at a fixed width, so Swing computes the right (multi-line) height. */
	static String wrap(String text, int width)
	{
		return "<html><body style='width:" + width + "px'>" + text + "</body></html>";
	}

	static String duration(long millis)
	{
		long minutes = millis / 60_000;
		long hours = minutes / 60;
		minutes %= 60;
		if (hours > 0)
		{
			return hours + "h " + minutes + "m";
		}
		if (minutes > 0)
		{
			return minutes + "m";
		}
		return millis > 0 ? "<1m" : "0m";
	}

	static void stretch(JComponent c)
	{
		c.setAlignmentX(0f);
		c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
	}
}
