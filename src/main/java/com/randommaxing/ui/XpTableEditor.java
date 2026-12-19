package com.randommaxing.ui;

import com.randommaxing.engine.XpTable;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Edits the XP table (XP per objective by skill level), with copy and paste for sharing it. */
final class XpTableEditor extends JPanel
{
	private static final Color ERROR = new Color(255, 110, 100);

	private final DefaultTableModel model = new DefaultTableModel(new Object[]{"Skill level", "Min XP", "Max XP"}, 0)
	{
		@Override
		public boolean isCellEditable(int row, int column)
		{
			return column > 0;
		}
	};
	private final JTable table = new JTable(model);
	private final JLabel message = UiKit.label(" ", FontManager.getRunescapeFont(), UiKit.MUTED);

	XpTableEditor(String current, Consumer<String> onSave, Runnable close)
	{
		setLayout(new BorderLayout(0, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		add(UiKit.label(UiKit.wrap("When you get an XP objective, its size is a random amount between the minimum and maximum "
			+ "for that skill's level. Click a number to change it.<br><br>"
			+ "Levels 99 and up are for skills you keep training past 99.", 300), FontManager.getRunescapeFont(), Color.WHITE),
			BorderLayout.NORTH);

		table.setFont(FontManager.getRunescapeFont());
		table.getTableHeader().setFont(FontManager.getRunescapeFont());
		table.getTableHeader().setReorderingAllowed(false);
		table.setRowHeight(20);
		table.setShowGrid(true);
		table.setGridColor(ColorScheme.DARK_GRAY_COLOR);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		table.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		table.setForeground(Color.WHITE);
		table.setSelectionBackground(new Color(60, 45, 20));
		table.setSelectionForeground(Color.WHITE);
		table.getTableHeader().setBackground(ColorScheme.DARK_GRAY_COLOR);
		table.getTableHeader().setForeground(UiKit.GOLD);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setColumnHeaderView(table.getTableHeader());
		scroll.getViewport().setBackground(ColorScheme.DARKER_GRAY_COLOR);
		scroll.setPreferredSize(new Dimension(330, 20 * 19 + 28));
		add(scroll);

		JButton copy = UiKit.button("Copy");
		copy.setToolTipText("Copies the table as text, to share or keep.");
		copy.addActionListener(e ->
		{
			XpTable t = read();
			if (t != null)
			{
				Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(t.format()), null);
				say("Copied. Paste it anywhere to share it.", UiKit.COMPLETE);
			}
		});
		JButton paste = UiKit.button("Paste");
		paste.setToolTipText("Loads a table you copied, also from a spreadsheet.");
		paste.addActionListener(e ->
		{
			try
			{
				load((String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor));
			}
			catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException | IllegalStateException ex)
			{
				say("There is no text to paste.", ERROR);
			}
		});
		JButton reset = UiKit.button("Default");
		reset.setToolTipText("Puts the plugin's own numbers back.");
		reset.addActionListener(e ->
		{
			fillTable(XpTable.DEFAULT);
			say("Default numbers loaded. Press Save to use them.", Color.WHITE);
		});
		JButton save = UiKit.button("Save");
		save.addActionListener(e ->
		{
			XpTable t = read();
			if (t != null)
			{
				String text = t.format();
				onSave.accept(text.equals(XpTable.DEFAULT.format()) ? "" : text);
				close.run();
			}
		});
		JButton cancel = UiKit.button("Cancel");
		cancel.addActionListener(e -> close.run());
		JPanel south = new JPanel();
		south.setOpaque(false);
		south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
		south.add(UiKit.fill(message));
		south.add(UiKit.buttonsRow(copy, paste, reset));
		south.add(UiKit.buttonsRow(save, cancel));
		add(south, BorderLayout.SOUTH);
		fillTable(XpTable.saved(current));
	}

	/** Loads pasted text, or says what is wrong with it and keeps the table. */
	void load(String text)
	{
		try
		{
			fillTable(XpTable.parse(text));
			say("Table loaded. Press Save to use it.", UiKit.COMPLETE);
		}
		catch (IllegalArgumentException e)
		{
			say(e.getMessage(), ERROR);
		}
	}

	private void fillTable(XpTable t)
	{
		if (table.isEditing())
		{
			table.getCellEditor().cancelCellEditing();
		}
		model.setRowCount(0);
		for (XpTable.Row r : t.getRows())
		{
			model.addRow(new Object[]{r.from + "-" + r.to, UiKit.num(r.min), UiKit.num(r.max)});
		}
	}

	/** The table as typed, or null (with the reason shown) when something is wrong. */
	private XpTable read()
	{
		if (table.isEditing())
		{
			table.getCellEditor().stopCellEditing();
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < model.getRowCount(); i++)
		{
			for (int c = 1; c < 3; c++)
			{
				if (XpTable.amount(String.valueOf(model.getValueAt(i, c))) < 1)
				{
					say("Levels " + model.getValueAt(i, 0) + ": type a number, like 1500 or 1.5k.", ERROR);
					return null;
				}
			}
			sb.append(model.getValueAt(i, 0)).append(": ").append(model.getValueAt(i, 1)).append(" - ")
				.append(model.getValueAt(i, 2)).append('\n');
		}
		try
		{
			return XpTable.parse(sb.toString());
		}
		catch (IllegalArgumentException e)
		{
			say(e.getMessage(), ERROR);
			return null;
		}
	}

	private void say(String text, Color color)
	{
		message.setForeground(color);
		message.setText(text);
	}

	static void open(Component parent, String current, Consumer<String> onSave)
	{
		Window owner = SwingUtilities.getWindowAncestor(parent);
		JDialog d = new JDialog(owner, "Random Maxing: XP table", java.awt.Dialog.ModalityType.DOCUMENT_MODAL);
		d.setContentPane(new XpTableEditor(current, onSave, d::dispose));
		d.pack();
		d.setLocationRelativeTo(owner);
		d.setVisible(true);
	}

	/** Asks for a minimum and maximum until they make sense or the player cancels. */
	static void askRange(Component parent, String what, int min, int max, int limit, BiConsumer<Integer, Integer> onSave)
	{
		JTextField lo = new JTextField(UiKit.num(min));
		JTextField hi = new JTextField(UiKit.num(max));
		String error = "";
		while (true)
		{
			Object[] form = {error.isEmpty() ? what : what + "\n" + error, "Minimum:", lo, "Maximum:", hi};
			if (JOptionPane.showConfirmDialog(parent, form, "Random Maxing", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
			{
				return;
			}
			int a = XpTable.amount(lo.getText());
			int b = XpTable.amount(hi.getText());
			if (a >= 1 && b >= a && b <= limit)
			{
				onSave.accept(a, b);
				return;
			}
			error = a < 1 || b < 1 ? "Type numbers of 1 or more." : b < a ? "The minimum is above the maximum."
				: "The most it can be is " + UiKit.num(limit) + ".";
		}
	}
}
