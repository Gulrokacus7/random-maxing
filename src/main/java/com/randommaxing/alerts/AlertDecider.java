package com.randommaxing.alerts;

/** Decides whether an idle activity should be announced, and how, with a cooldown between announcements. */
public final class AlertDecider
{
	/** The shortest gap between two delivered alerts, in milliseconds. */
	public static final long COOLDOWN_MS = 3000;

	/** How an alert is delivered. */
	public enum Delivery
	{
		NONE, SOUND, FLASH, BOTH
	}

	private long lastAlertAt;

	public AlertDecider()
	{
		lastAlertAt = Long.MIN_VALUE / 2;
	}

	/** Returns how this activity should be announced now, or NONE if it is suppressed or cooled down. */
	public Delivery decide(AlertActivity activity, AlertSettings s, boolean focused, long nowMillis)
	{
		if (activity == null || !s.master || !s.enabled.contains(activity))
		{
			return Delivery.NONE;
		}
		if (s.onlyUnfocused && focused)
		{
			return Delivery.NONE;
		}
		if (!s.sound && !s.flash)
		{
			return Delivery.NONE;
		}
		if (nowMillis - lastAlertAt < COOLDOWN_MS)
		{
			return Delivery.NONE;
		}

		lastAlertAt = nowMillis;
		if (s.sound && s.flash)
		{
			return Delivery.BOTH;
		}
		if (s.sound)
		{
			return Delivery.SOUND;
		}
		return Delivery.FLASH;
	}
}
