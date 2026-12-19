package com.randommaxing.bonus;

import java.awt.Color;

/** The color a new bonus objective glows in. */
public enum GlowColor
{
	GOLD("Gold", new Color(255, 190, 40)),
	RED("Red", new Color(255, 50, 50)),
	ORANGE("Orange", new Color(255, 120, 20)),
	GREEN("Green", new Color(60, 230, 80)),
	BLUE("Blue", new Color(70, 160, 255)),
	PURPLE("Purple", new Color(190, 90, 255)),
	PINK("Pink", new Color(255, 100, 190)),
	WHITE("White", new Color(255, 255, 255));

	private final String label;
	private final Color color;

	GlowColor(String label, Color color)
	{
		this.label = label;
		this.color = color;
	}

	public Color getColor()
	{
		return color;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
