package com.randommaxing.ui;

import lombok.RequiredArgsConstructor;

/** One option of the Settings tab's fine-tuning part. Its value is in {@link PanelSnapshot#settings}. */
@RequiredArgsConstructor
public final class FineOption
{
	final String section;
	final String key;
	final String name;
	final String description;
	/** For numbers. */
	final int min;
	final int max;
}
