package com.randommaxing.alerts;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How long the screen flash lasts. */
@RequiredArgsConstructor
public enum FlashLength
{
	SHORT("Short", 1000),
	MEDIUM("Medium", 2000),
	LONG("Long", 4000);

	private final String label;
	/** The length of the flash in milliseconds. */
	@Getter
	private final long millis;

	@Override
	public String toString()
	{
		return label;
	}
}
