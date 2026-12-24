package com.randommaxing.alerts;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How long an activity must have been stopped before the alert fires. */
@RequiredArgsConstructor
public enum AlertDelay
{
	IMMEDIATE("Right away", 0),
	S3("3 seconds", 3),
	S5("5 seconds", 5),
	S10("10 seconds", 10),
	S15("15 seconds", 15),
	S30("30 seconds", 30);

	private final String label;
	/** How many seconds the activity must be stopped for. */
	@Getter
	private final int seconds;

	@Override
	public String toString()
	{
		return label;
	}
}
