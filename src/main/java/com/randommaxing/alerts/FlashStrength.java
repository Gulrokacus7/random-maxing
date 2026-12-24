package com.randommaxing.alerts;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How strong the screen flash is: edge glow width and the alphas of the edge line and screen tint. */
@RequiredArgsConstructor
public enum FlashStrength
{
	SUBTLE("Subtle", 10, 0.55f, 0f),
	MEDIUM("Medium", 18, 0.75f, 0.08f),
	STRONG("Strong", 28, 0.9f, 0.18f);

	private final String label;
	/** Edge glow width in pixels. */
	@Getter
	private final int border;
	/** Alpha (0..1) of the outermost edge line at full brightness. */
	@Getter
	private final float edgeAlpha;
	/** Alpha (0..1) of a tint over the whole screen at full brightness (0 = none). */
	@Getter
	private final float fillAlpha;

	@Override
	public String toString()
	{
		return label;
	}
}
