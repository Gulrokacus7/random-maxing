package com.randommaxing.clog;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

/**
 * Draws a small marker beside each page in the game's Collection Log list that Random Maxing hasn't
 * synced yet, so you know which pages to open. Only draws; never clicks anything.
 */
public final class UnsyncedPagesOverlay extends Overlay
{
	private static final int[] LISTS = {
		InterfaceID.Collection.BOSS_CONTAINER, InterfaceID.Collection.RAID_CONTAINER, InterfaceID.Collection.CLUE_CONTAINER,
		InterfaceID.Collection.MINIGAME_CONTAINER, InterfaceID.Collection.OTHER_CONTAINER};
	private static final Color FILL = new Color(40, 140, 230);

	private final Client client;
	private final Supplier<LogStructure> structure;
	private final Supplier<LogState> state;
	private final Supplier<Boolean> enabled;

	public UnsyncedPagesOverlay(Client client, Supplier<LogStructure> structure, Supplier<LogState> state, Supplier<Boolean> enabled)
	{
		this.client = client;
		this.structure = structure;
		this.state = state;
		this.enabled = enabled;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		LogStructure s = structure.get();
		LogState st = state.get();
		if (!enabled.get() || s == null || st == null || LogTracker.knowsWholeLog(st))
		{
			return null;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		for (int id : LISTS)
		{
			Widget list = client.getWidget(id);
			if (list == null || list.isHidden())
			{
				continue;
			}
			Widget[] rows = list.getDynamicChildren();
			if (rows == null)
			{
				continue;
			}
			Shape clip = g.getClip();
			Rectangle view = list.getBounds();
			g.setClip(view);
			for (Widget row : rows)
			{
				if (row == null || row.getText() == null || row.getText().isEmpty())
				{
					continue;
				}
				LogPage page = s.page(Text.removeTags(row.getText()).trim());
				if (page == null || LogTracker.isSynced(st, page))
				{
					continue;
				}
				Rectangle r = row.getBounds();
				if (!r.intersects(view))
				{
					continue;
				}
				int d = 9;
				int x = view.x + view.width - d - 4;
				int y = r.y + (r.height - d) / 2;
				g.setColor(FILL);
				g.fillOval(x, y, d, d);
				g.setColor(Color.WHITE);
				g.setStroke(new BasicStroke(1f));
				g.drawOval(x, y, d, d);
			}
			g.setClip(clip);
		}
		return null;
	}
}
