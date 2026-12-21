package com.randommaxing.alerts;

/** How strong the screen flash is: edge glow width and the alphas of the edge line and screen tint. */
public enum FlashStrength
{
	SUBTLE("Subtle", 10, 0.55f, 0f),
	MEDIUM("Medium", 18, 0.75f, 0.08f),
	STRONG("Strong", 28, 0.9f, 0.18f);

	private final String label;
	private final int border;
	private final float edgeAlpha;
	private final float fillAlpha;

	FlashStrength(String label, int border, float edgeAlpha, float fillAlpha)
	{
		this.label = label;
		this.border = border;
		this.edgeAlpha = edgeAlpha;
		this.fillAlpha = fillAlpha;
	}

	/** Edge glow width in pixels. */
	public int getBorder()
	{
		return border;
	}

	/** Alpha (0..1) of the outermost edge line at full brightness. */
	public float getEdgeAlpha()
	{
		return edgeAlpha;
	}

	/** Alpha (0..1) of a tint over the whole screen at full brightness (0 = none). */
	public float getFillAlpha()
	{
		return fillAlpha;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
