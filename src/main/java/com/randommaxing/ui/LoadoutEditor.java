package com.randommaxing.ui;

import com.randommaxing.bonus.BonusKind;
import com.randommaxing.engine.Skills;
import com.randommaxing.loadout.Loadout;
import com.randommaxing.loadout.LoadoutItem;
import com.randommaxing.loadout.LoadoutLinks;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Edits one bank loadout: its name, what it's for, and its items. Items are added in the bank. */
final class LoadoutEditor extends JPanel
{
	private static final String PICK = "Add a skill or bonus...";

	private final Loadout loadout;
	private final JTextField name = new JTextField();
	private final JPanel uses = new JPanel();
	private final JComboBox<String> add = new JComboBox<>();
	private final JCheckBox preferred;
	private final JCheckBox on;
	private final DefaultTableModel model = new DefaultTableModel(new Object[]{"Item", "Amount", "Exact item", "Note"}, 0)
	{
		@Override
		public boolean isCellEditable(int row, int column)
		{
			return column > 0;
		}

		@Override
		public Class<?> getColumnClass(int column)
		{
			return column == 2 ? Boolean.class : String.class;
		}
	};
	private final JTable table = new JTable(model);

	LoadoutEditor(Loadout original, Consumer<Loadout> onSave, Runnable onDelete, Runnable close)
	{
		loadout = original.copy();
		if (loadout.isPlaced())
		{
			// List them the way they show in the bank.
			loadout.pin();
		}
		setLayout(new BorderLayout(0, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JPanel top = column();
		name.setText(loadout.getName());
		name.setFont(FontManager.getRunescapeFont());
		name.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		name.setForeground(Color.WHITE);
		name.setCaretColor(Color.WHITE);
		top.add(row("Name", name));
		uses.setLayout(new BoxLayout(uses, BoxLayout.Y_AXIS));
		uses.setOpaque(false);
		top.add(UiKit.subHeader("Use it for"));
		top.add(uses);
		Map<String, String> choices = choices();
		add.addItem(PICK);
		choices.keySet().forEach(add::addItem);
		add.setMaximumRowCount(16);
		UiKit.styleCombo(add);
		add.addActionListener(e ->
		{
			String link = choices.get((String) add.getSelectedItem());
			if (link != null)
			{
				if (!loadout.getLinks().contains(link))
				{
					loadout.getLinks().add(link);
				}
				add.setSelectedItem(PICK);
				drawUses();
			}
		});
		top.add(UiKit.fill(add));
		preferred = UiKit.check("Show only this one when others are for the same thing", loadout.isPreferred());
		on = UiKit.check("Use this loadout", !loadout.isDisabled());
		top.add(UiKit.fill(preferred));
		top.add(UiKit.fill(on));
		top.add(UiKit.subHeader("Items"));
		add(top, BorderLayout.NORTH);

		table.setFont(FontManager.getRunescapeFont());
		table.setRowHeight(20);
		table.setGridColor(ColorScheme.DARK_GRAY_COLOR);
		table.setShowGrid(true);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		table.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		table.setForeground(Color.WHITE);
		table.setSelectionBackground(new Color(60, 45, 20));
		table.setSelectionForeground(Color.WHITE);
		table.getTableHeader().setFont(FontManager.getRunescapeFont());
		table.getTableHeader().setReorderingAllowed(false);
		table.getTableHeader().setBackground(ColorScheme.DARK_GRAY_COLOR);
		table.getTableHeader().setForeground(UiKit.GOLD);
		table.getColumnModel().getColumn(0).setPreferredWidth(170);
		table.getColumnModel().getColumn(1).setPreferredWidth(55);
		table.getColumnModel().getColumn(2).setPreferredWidth(70);
		table.getColumnModel().getColumn(3).setPreferredWidth(125);
		for (LoadoutItem i : loadout.getItems())
		{
			model.addRow(new Object[]{i.getName(), i.getQuantity() == 0 ? "any" : String.valueOf(i.getQuantity()), i.isExact(),
				i.getNote() == null ? "" : i.getNote()});
		}
		JScrollPane scroll = new JScrollPane(table);
		scroll.setColumnHeaderView(table.getTableHeader());
		scroll.getViewport().setBackground(ColorScheme.DARKER_GRAY_COLOR);
		scroll.setPreferredSize(new Dimension(430, 200));
		add(scroll);

		JPanel south = column();
		south.add(UiKit.fill(UiKit.label(UiKit.wrap(loadout.getItems().isEmpty()
			? "Nothing here yet. In your bank, right-click the dice and choose Set up."
			: "\"Exact item\" off: other charges or doses of it count too.", 420), FontManager.getRunescapeFont(), UiKit.MUTED)));
		JButton up = UiKit.button("Move up");
		up.addActionListener(e -> move(-1));
		JButton down = UiKit.button("Move down");
		down.addActionListener(e -> move(1));
		JButton remove = UiKit.button("Remove item");
		remove.addActionListener(e -> remove());
		JButton save = UiKit.button("Save");
		save.addActionListener(e ->
		{
			onSave.accept(read());
			close.run();
		});
		JButton cancel = UiKit.button("Cancel");
		cancel.addActionListener(e -> close.run());
		JButton delete = UiKit.danger("Delete loadout");
		delete.addActionListener(e ->
		{
			if (JOptionPane.showConfirmDialog(this, "Delete " + loadout.getName() + "? This can't be undone.", "Random Maxing",
				JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
			{
				onDelete.run();
				close.run();
			}
		});
		south.add(UiKit.buttonsRow(up, down, remove));
		south.add(UiKit.buttonsRow(save, cancel, delete));
		add(south, BorderLayout.SOUTH);
		drawUses();
	}

	/** Everything a loadout can be for: bonuses first, then skills. */
	private static Map<String, String> choices()
	{
		Map<String, String> out = new LinkedHashMap<>();
		for (BonusKind k : LoadoutLinks.offered())
		{
			out.put("Bonus: " + k.getLabel(), LoadoutLinks.bonus(k));
		}
		for (Skill s : Skills.TRAINABLE)
		{
			out.put(s.getName(), LoadoutLinks.skill(s));
		}
		return out;
	}

	private void drawUses()
	{
		uses.removeAll();
		for (String link : new ArrayList<>(loadout.getLinks()))
		{
			JPanel row = new JPanel(new BorderLayout(6, 0));
			row.setOpaque(false);
			row.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 0));
			row.add(UiKit.label(LoadoutLinks.describe(link), FontManager.getRunescapeFont(), Color.WHITE), BorderLayout.CENTER);
			JButton x = UiKit.smallButton("Remove");
			x.addActionListener(e ->
			{
				loadout.getLinks().remove(link);
				drawUses();
			});
			row.add(x, BorderLayout.EAST);
			uses.add(UiKit.fill(row));
		}
		if (loadout.getLinks().isEmpty())
		{
			uses.add(UiKit.fill(UiKit.label("Nothing, so it won't show in your bank.", FontManager.getRunescapeFont(), UiKit.MUTED)));
		}
		uses.revalidate();
		uses.repaint();
		Window w = SwingUtilities.getWindowAncestor(this);
		if (w != null)
		{
			w.pack();
		}
	}

	private void stopEditing()
	{
		if (table.isEditing())
		{
			table.getCellEditor().stopCellEditing();
		}
	}

	private void move(int by)
	{
		stopEditing();
		int from = table.getSelectedRow();
		int to = from + by;
		if (from < 0 || to < 0 || to >= model.getRowCount())
		{
			return;
		}
		model.moveRow(from, from, to);
		loadout.swap(from, to);
		table.setRowSelectionInterval(to, to);
	}

	private void remove()
	{
		stopEditing();
		int[] rows = table.getSelectedRows();
		for (int i = rows.length - 1; i >= 0; i--)
		{
			model.removeRow(rows[i]);
			loadout.getItems().remove(rows[i]);
		}
	}

	/** The loadout as edited. An amount that isn't a number means any amount. */
	Loadout read()
	{
		stopEditing();
		Loadout l = loadout.copy();
		l.setName(Loadout.cleanName(name.getText()));
		l.setPreferred(preferred.isSelected());
		l.setDisabled(!on.isSelected());
		List<LoadoutItem> items = l.getItems();
		for (int i = 0; i < items.size(); i++)
		{
			String typed = String.valueOf(model.getValueAt(i, 1)).replaceAll("[,\\s]", "");
			items.get(i).setQuantity(typed.matches("\\d{1,9}") ? Integer.parseInt(typed) : 0);
			items.get(i).setExact(Boolean.TRUE.equals(model.getValueAt(i, 2)));
			String note = String.valueOf(model.getValueAt(i, 3)).trim();
			items.get(i).setNote(note.isEmpty() ? null : note);
		}
		return l;
	}

	private static JPanel column()
	{
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		return p;
	}

	private static JComponent row(String label, JComponent c)
	{
		JPanel row = new JPanel(new BorderLayout(8, 0));
		row.setOpaque(false);
		JLabel l = UiKit.label(label, FontManager.getRunescapeFont(), UiKit.TEXT);
		row.add(l, BorderLayout.WEST);
		row.add(c, BorderLayout.CENTER);
		return UiKit.fill(row);
	}

	static void open(Component parent, Loadout l, Consumer<Loadout> onSave, Runnable onDelete)
	{
		Window owner = SwingUtilities.getWindowAncestor(parent);
		JDialog d = new JDialog(owner, "Random Maxing: " + l.getName(), java.awt.Dialog.ModalityType.DOCUMENT_MODAL);
		d.setContentPane(new LoadoutEditor(l, onSave, onDelete, d::dispose));
		d.pack();
		d.setLocationRelativeTo(owner);
		d.setVisible(true);
	}
}
