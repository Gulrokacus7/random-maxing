package com.randommaxing.bonus;

import lombok.RequiredArgsConstructor;

/** Where a bonus objective shows on the game screen. */
@RequiredArgsConstructor
public enum BonusBoxMode
{
	TOGETHER("Progress box"),
	SEPARATE("Its own box"),
	OFF("Don't show");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
