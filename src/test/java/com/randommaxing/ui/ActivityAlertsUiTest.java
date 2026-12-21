package com.randommaxing.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.randommaxing.RandomMaxingConfig;
import com.randommaxing.alerts.ActivityMonitor;
import com.randommaxing.alerts.AlertActivity;
import com.randommaxing.bonus.BonusOverlay;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JCheckBox;
import net.runelite.api.gameval.AnimationID;
import org.junit.Test;

public class ActivityAlertsUiTest
{
	private static BonusOverlay.View box(Boolean alertsOn)
	{
		BonusOverlay.View v = new BonusOverlay.View("Mining: Gain 10,000 XP", "2,000 / 10,000 XP (20%)", 0.2, null,
			null, null, null, true);
		v.alertsOn = alertsOn;
		return v;
	}

	private static Rectangle drawnPill(BonusOverlay.View v)
	{
		BonusOverlay o = new BonusOverlay(() -> v);
		BufferedImage img = new BufferedImage(220, 200, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		o.render(g);
		g.dispose();
		return o.pillArea();
	}

	@Test
	public void theSwitchIsTheTopRowOfTheProgressBox()
	{
		Rectangle on = drawnPill(box(true));
		assertNotNull(on);
		assertTrue("first row", on.y < 12);
		assertNotNull(drawnPill(box(false)));
		// The separate bonus box has no switch.
		assertNull(drawnPill(box(null)));
		// Nothing drawn, nothing to click.
		BonusOverlay empty = new BonusOverlay(() -> null);
		empty.render(new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics());
		assertNull(empty.pillArea());
	}

	@Test
	public void theSwitchStartsOffAndThreeActivitiesStartOn() throws Exception
	{
		RandomMaxingConfig defaults = new RandomMaxingConfig()
		{
		};
		assertFalse(defaults.alertsOn());
		Map<String, Object> s = new HashMap<>();
		s.put("alertActivities", defaults.alertActivities());
		Set<AlertActivity> expected = EnumSet.noneOf(AlertActivity.class);
		for (AlertActivity a : AlertActivity.values())
		{
			if (a.isOnByDefault())
			{
				expected.add(a);
			}
		}
		assertEquals(EnumSet.of(AlertActivity.MINING, AlertActivity.FISHING, AlertActivity.WOODCUTTING), expected);
		assertEquals(expected, SettingsView.alertActivities(s));
	}

	@Test
	public void activityListIgnoresJunk()
	{
		Map<String, Object> s = new HashMap<>();
		s.put("alertActivities", " COOKING ,NOPE,,AGILITY");
		assertEquals(EnumSet.of(AlertActivity.COOKING, AlertActivity.AGILITY), SettingsView.alertActivities(s));
		assertTrue(SettingsView.alertActivities(new HashMap<>()).isEmpty());
	}

	@Test
	public void tickingAnActivityKeepsTheOthersAndTheSwitch()
	{
		SettingsView view = new SettingsView(() -> { });
		Map<String, Object> saved = new HashMap<>();
		view.setActions(new SettingsActions()
		{
			@Override
			public void set(String key, Object value)
			{
				saved.put(key, value);
			}
		});
		PanelSnapshot snap = PanelSnapshot.loggedOut();
		snap.settings.put("alertsOn", false);
		snap.settings.put("alertActivities", "MINING,FISHING,WOODCUTTING");
		view.update(snap);
		click(view, "Cooking");
		assertEquals("MINING,FISHING,WOODCUTTING,COOKING", saved.get("alertActivities"));
		assertFalse(saved.containsKey("alertsOn"));
		saved.clear();
		click(view, "Activity alerts");
		assertEquals(true, saved.get("alertsOn"));
		assertFalse("the switch leaves the activities alone", saved.containsKey("alertActivities"));
	}

	@Test
	public void onlyTheClickAndTheSettingsTabChangeTheSwitch() throws Exception
	{
		String src = new String(Files.readAllBytes(Paths.get("src/main/java/com/randommaxing/RandomMaxingPlugin.java")), StandardCharsets.UTF_8);
		Matcher m = Pattern.compile("setConfiguration\\([^;]*\"alertsOn\"").matcher(src);
		int writes = 0;
		while (m.find())
		{
			writes++;
		}
		assertEquals("only the box click writes it (the Settings tab goes through applySetting)", 1, writes);
	}

	@Test
	public void resetKeepsTheDelaySetting()
	{
		ActivityMonitor m = new ActivityMonitor();
		m.setDelayTicks(9);
		m.reset();
		for (int t = 1; t <= 5; t++)
		{
			m.tick(t, AnimationID.HUMAN_HARPOON, false);
		}
		for (int t = 6; t <= 13; t++)
		{
			assertNull("still within 9 ticks", m.tick(t, -1, false));
		}
		assertEquals(AlertActivity.FISHING, m.tick(14, -1, false));
	}

	private static void click(Container root, String text)
	{
		JCheckBox c = find(root, text);
		assertNotNull(text, c);
		c.doClick();
	}

	private static JCheckBox find(Container root, String text)
	{
		for (Component c : root.getComponents())
		{
			if (c instanceof JCheckBox && ((JCheckBox) c).getText().replaceAll("<[^>]*>", "").trim().equals(text))
			{
				return (JCheckBox) c;
			}
			if (c instanceof Container)
			{
				JCheckBox f = find((Container) c, text);
				if (f != null)
				{
					return f;
				}
			}
		}
		return null;
	}
}
