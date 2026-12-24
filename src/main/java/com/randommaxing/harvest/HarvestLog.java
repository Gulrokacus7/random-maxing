package com.randommaxing.harvest;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.Getter;

/** Everything an account has harvested since counting started. Saved as JSON. */
@Getter
public class HarvestLog
{
	private long since;
	/** Produce name to how many. */
	private Map<String, Integer> items = new LinkedHashMap<>();
	private int birdhouses;
	private int nests;
	private int feathers;

	void add(Produce p, int n, long now)
	{
		start(now);
		items.merge(p.name(), n, Integer::sum);
	}

	void birdhouse(int nests, int feathers, long now)
	{
		start(now);
		birdhouses++;
		this.nests += nests;
		this.feathers += feathers;
	}

	private void start(long now)
	{
		if (since == 0)
		{
			since = now;
		}
	}

	public int of(Produce p)
	{
		return items.getOrDefault(p.name(), 0);
	}

	public int of(Produce.Group g)
	{
		int n = 0;
		for (Produce p : Produce.values())
		{
			n += p.group == g ? of(p) : 0;
		}
		return n;
	}

	void repair()
	{
		if (items == null)
		{
			items = new LinkedHashMap<>();
		}
		items.values().removeIf(Objects::isNull);
	}

	public HarvestLog copy()
	{
		HarvestLog c = new HarvestLog();
		c.since = since;
		c.items = new LinkedHashMap<>(items);
		c.birdhouses = birdhouses;
		c.nests = nests;
		c.feathers = feathers;
		return c;
	}
}
