package com.randommaxing.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The Home tab's "Show XP box" / "Show bonus box" buttons say why the box is hidden when it fits. */
public class ShowBoxLabelTest
{
	@Test
	public void saysWhyWhenShort()
	{
		assertEquals("Show XP box", ObjectiveView.showLabel("Show XP box", null));
		assertEquals("Show XP box (12m left)", ObjectiveView.showLabel("Show XP box", "hidden 12m"));
		assertEquals("Show XP box (1h 30m left)", ObjectiveView.showLabel("Show XP box", "hidden 1h 30m"));
		assertEquals("Show bonus box (until login)", ObjectiveView.showLabel("Show bonus box", "hidden until next login"));
		// Too long for the button: the tooltip says it.
		assertEquals("Show XP box", ObjectiveView.showLabel("Show XP box", "hidden until you leave this area"));
	}
}
