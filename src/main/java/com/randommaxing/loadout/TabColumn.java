package com.randommaxing.loadout;

/**
 * Where the dice goes in the bank's tag tab column: the first spot, with the tag tabs one spot lower.
 * Like any tab, it scrolls away with the list. Numbers are Bank Tags' own: a 41 pixel spot per tab from
 * y 62, with a 20 pixel arrow above and below.
 */
final class TabColumn
{
	static final int TOP = 62;
	/** Where the scrolling area behind the tabs starts. */
	static final int AREA = 61;
	static final int SPOT = 41;
	static final int ARROW = 20;

	/** The dice's y, or -1 while it is scrolled away. */
	final int diceY;
	/** How far the tag tabs move down. */
	final int shift;
	/** Every tab fits exactly, so nothing can scroll: the arrows' space makes room for the dice. */
	final boolean hideArrows;
	/** The lowest y a tab may start at. */
	final int lastY;

	private TabColumn(int diceY, int shift, boolean hideArrows, int lastY)
	{
		this.diceY = diceY;
		this.shift = shift;
		this.hideArrows = hideArrows;
		this.lastY = lastY;
	}

	/** @param tabs tag tabs the player has; @param spots tabs that fit; @param scrolled tabs scrolled past */
	static TabColumn of(int tabs, int spots, int scrolled)
	{
		int last = TOP + (spots - 1) * SPOT;
		if (tabs > 0 && tabs == spots)
		{
			return new TabColumn(TOP - ARROW, SPOT - ARROW, true, last + SPOT - ARROW);
		}
		return scrolled > 0 ? new TabColumn(-1, 0, false, last) : new TabColumn(TOP, SPOT, false, last);
	}
}
