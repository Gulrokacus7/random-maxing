package com.randommaxing.alerts;

/** The sound an activity alert plays. */
public enum AlertSound
{
	CHIME("Soft chime", "chime.wav"),
	BELL("Short bell", "bell.wav"),
	PING("Ping", "ping.wav");

	private final String label;
	private final String file;

	AlertSound(String label, String file)
	{
		this.label = label;
		this.file = file;
	}

	/** The name of the sound file to play. */
	public String getFile()
	{
		return file;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
