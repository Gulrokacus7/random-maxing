package com.randommaxing.harvest;

/** A filled-in log for the pictures. */
public final class HarvestSamples
{
	private HarvestSamples()
	{
	}

	public static HarvestLog log()
	{
		HarvestLog h = new HarvestLog();
		long now = 1_797_700_000_000L;
		h.add(Produce.RANARR, 1284, now);
		h.add(Produce.TORSTOL, 96, now);
		h.add(Produce.SNAPE_GRASS, 412, now);
		h.add(Produce.WHITE_BERRIES, 32, now);
		h.add(Produce.POTATO_CACTI, 84, now);
		h.add(Produce.ULTRACOMPOST, 60, now);
		h.birdhouse(3, 60, now);
		h.birdhouse(5, 30, now);
		return h;
	}
}
