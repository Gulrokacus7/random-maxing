package com.randommaxing.bonus;

import static org.junit.Assert.*;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

public class QuickIconsTest
{
	private static BonusOverlay.View view()
	{
		BonusOverlay.View v = new BonusOverlay.View("Herb run", "Herb patches ready", "0 / 10", false);
		v.more = Collections.singletonList(new String[]{"Birdhouse run", "0 / 4"});
		v.ids = Arrays.asList("a", "b");
		v.completable = new HashSet<>(Collections.singletonList("a"));
		return v;
	}

	private static void draw(BonusOverlay o)
	{
		BufferedImage img = new BufferedImage(260, 300, BufferedImage.TYPE_INT_ARGB);
		o.render(img.createGraphics());
	}

	@Test
	public void noIconsUnlessTheMouseIsOverAnObjective()
	{
		AtomicReference<Point> mouse = new AtomicReference<>(null);
		BonusOverlay box = new BonusOverlay(QuickIconsTest::view);
		box.setBounds(new Rectangle(10, 10, BonusOverlay.WIDTH, 120));
		box.setMouse(mouse::get);
		draw(box);
		assertNull(box.iconAt(new Point(100, 30)));

		// Over the first objective: clock, check and "..." (it can be completed).
		mouse.set(new Point(10 + 20, 10 + 18));
		draw(box);
		int found = 0;
		for (int y = 10; y < 130; y++)
		{
			for (int x = 10; x < 10 + BonusOverlay.WIDTH; x++)
			{
				BonusOverlay.IconHit h = box.iconAt(new Point(x, y));
				if (h != null && h.id.equals("a"))
				{
					found |= 1 << h.quick.ordinal();
				}
			}
		}
		assertEquals("snooze, complete and more", 7, found);
	}

	@Test
	public void anObjectiveThatCannotBeCompletedGetsOnlyClockAndMore()
	{
		AtomicReference<Point> mouse = new AtomicReference<>(null);
		BonusOverlay box = new BonusOverlay(QuickIconsTest::view);
		box.setBounds(new Rectangle(0, 0, BonusOverlay.WIDTH, 140));
		box.setMouse(mouse::get);
		int found = 0;
		for (int my = 0; my < 140 && found == 0; my += 2)
		{
			mouse.set(new Point(20, my));
			draw(box);
			for (int y = 0; y < 140; y++)
			{
				for (int x = 0; x < BonusOverlay.WIDTH; x++)
				{
					BonusOverlay.IconHit h = box.iconAt(new Point(x, y));
					if (h != null && h.id.equals("b"))
					{
						found |= 1 << h.quick.ordinal();
					}
				}
			}
		}
		assertEquals("snooze and more only", 5, found);
	}
}
