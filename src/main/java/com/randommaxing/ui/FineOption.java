package com.randommaxing.ui;

/** One option of the Settings tab's fine-tuning part. Its value is in {@link PanelSnapshot#settings}. */
public final class FineOption
{
	final String section;
	final String key;
	final String name;
	final String description;
	/** For numbers. */
	final int min;
	final int max;

	public FineOption(String section, String key, String name, String description, int min, int max)
	{
		this.section = section;
		this.key = key;
		this.name = name;
		this.description = description;
		this.min = min;
		this.max = max;
	}
}
