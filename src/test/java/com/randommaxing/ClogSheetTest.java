package com.randommaxing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.randommaxing.clog.ClogSheet;
import com.randommaxing.clog.LogCategory;
import com.randommaxing.clog.LogPage;
import com.randommaxing.clog.LogStructure;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class ClogSheetTest
{
	private static LogStructure structure()
	{
		Map<Integer, String> names = new HashMap<>();
		names.put(1, "Golden tench");
		names.put(2, "Pearl fishing rod");
		names.put(3, "Giant blue krill");
		names.put(4, "Heron");
		names.put(5, "Pharaoh's sceptre (uncharged), test");
		return new LogStructure(Arrays.asList(
			// Aerial Fishing counts for both Fishing and Hunter.
			new LogPage("Aerial Fishing", LogCategory.MINIGAMES, Arrays.asList(1, 2)),
			// Giant blue krill counts for Fishing and Sailing; it's on Miscellaneous and Sea Treasures.
			new LogPage("Miscellaneous", LogCategory.OTHER, Arrays.asList(3, 5)),
			new LogPage("Sea Treasures", LogCategory.OTHER, Arrays.asList(3)),
			new LogPage("All Pets", LogCategory.OTHER, Arrays.asList(4))), names);
	}

	@Test
	public void sharedClogsAreListedOnceWithEverySkill()
	{
		List<ClogSheet.Row> rows = ClogSheet.rows(structure());
		long tench = rows.stream().filter(r -> r.id == 1).count();
		assertEquals("one row per clog", 1, tench);
		ClogSheet.Row r1 = rows.stream().filter(r -> r.id == 1).findFirst().get();
		assertTrue(r1.skills.contains("Fishing"));
		assertTrue(r1.skills.contains("Hunter"));
		ClogSheet.Row krill = rows.stream().filter(r -> r.id == 3).findFirst().get();
		assertEquals(1, rows.stream().filter(r -> r.id == 3).count());
		assertTrue(krill.skills.contains("Fishing"));
		assertTrue(krill.skills.contains("Sailing"));
		assertTrue("its other log page is listed", krill.pages.contains("Sea Treasures") || krill.collections.contains("Sea Treasures"));
	}

	@Test
	public void bundledHintsAreReadFromTheCsv()
	{
		String csv = "\uFEFFItem ID,Item,Mouseover text\r\n"
			+ "3,Giant blue krill,\"Fish anywhere; \"\"rare\"\" drop, keep going\"\r\n"
			+ "1,Golden tench,\"Aerial fishing,\nany spot\"\r\n"
			+ "2,Pearl fishing rod,\r\n";
		Map<Integer, String> expected = new HashMap<>();
		expected.put(3, "Fish anywhere; \"rare\" drop, keep going");
		expected.put(1, "Aerial fishing,\nany spot");
		assertEquals(expected, ClogSheet.parseHints(csv));
	}
}
