package com.randommaxing.pathway;

import java.util.EnumSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** The pathways Mix of All can draw from, as a settings list (no retired pathways, no Mix of All itself). */
@RequiredArgsConstructor
public enum MixPathway
{
	HARMONIZED(PathwayId.HARMONIZED),
	NEXT_LEVEL(PathwayId.NEXT_LEVEL),
	ROTATION(PathwayId.ROTATION),
	MARATHON(PathwayId.MARATHON),
	DEPENDENCY(PathwayId.DEPENDENCY),
	ROGUE(PathwayId.ROGUE),
	WEIGHTED(PathwayId.WEIGHTED),
	REVERSE(PathwayId.REVERSE),
	BRACKETS(PathwayId.BRACKETS),
	BOSS(PathwayId.BOSS),
	SKILLING_CLOGS(PathwayId.SKILLING_CLOGS),
	SEASONAL(PathwayId.SEASONAL);

	private final PathwayId id;

	public static Set<PathwayId> toIds(Set<MixPathway> picks)
	{
		Set<PathwayId> out = EnumSet.noneOf(PathwayId.class);
		if (picks != null)
		{
			for (MixPathway m : picks)
			{
				out.add(m.id);
			}
		}
		return out;
	}

	@Override
	public String toString()
	{
		return id.getDisplayName();
	}
}
