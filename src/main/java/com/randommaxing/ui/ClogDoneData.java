package com.randommaxing.ui;

import java.util.List;
import lombok.RequiredArgsConstructor;

/** CLog Based Skilling has no required clogs left in the skills it may pick. */
@RequiredArgsConstructor
public final class ClogDoneData
{
	/** 99s (by name) that still have missing clogs but aren't allowed yet. */
	public final List<String> maxedLeft;
}
