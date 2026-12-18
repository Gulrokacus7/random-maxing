package com.randommaxing.ui;

import com.randommaxing.pathway.PathwayId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;

/** Pathway information computed on the client thread for the panel. Treated as read-only. */
public final class PathPanelData
{
	/** Active pathway id, or null for Random Roll. */
	public final String activePathway;
	/** Status line from the active pathway (e.g. "Rotation 2: 9 skills left"), or null. */
	public final String status;
	/** Simulated next assignments per pathway. */
	public final Map<PathwayId, List<List<Skill>>> previews;
	public final Map<PathwayId, List<String>> settings;
	/** Normalized progress toward 99 per skill, 0..1. */
	public final Map<Skill, Double> normalized;
	/** Current combat / 99 choices for the Setup sections (null in previews and tests). */
	public PathSetup setup;
	/** Current values of the options editable on the active card, by config key. */
	public Map<String, Object> options = new java.util.HashMap<>();

	public PathPanelData(String activePathway, String status, Map<PathwayId, List<List<Skill>>> previews,
		Map<PathwayId, List<String>> settings, Map<Skill, Double> normalized)
	{
		this.activePathway = activePathway;
		this.status = status;
		this.previews = Collections.unmodifiableMap(previews);
		this.settings = Collections.unmodifiableMap(settings);
		this.normalized = Collections.unmodifiableMap(normalized);
	}

	public PathwayId active()
	{
		return PathwayId.fromId(activePathway);
	}
}
