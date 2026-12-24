package com.randommaxing.alerts;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The sound an activity alert plays. */
@RequiredArgsConstructor
public enum AlertSound
{
	CHIME("Soft chime", "chime.wav"),
	BELL("Short bell", "bell.wav"),
	PING("Ping", "ping.wav");

	private final String label;
	/** The name of the sound file to play. */
	@Getter
	private final String file;

	@Override
	public String toString()
	{
		return label;
	}
}
