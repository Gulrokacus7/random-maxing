package com.randommaxing.ui;

import static org.junit.Assert.assertEquals;

import com.randommaxing.RandomMaxingConfig;
import java.lang.reflect.Method;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

public class SettingsViewTest
{
	@Test
	public void timesAreReadTheWayPeopleTypeThem()
	{
		assertEquals(45, SettingsView.parseMinutes("45"));
		assertEquals(45, SettingsView.parseMinutes(" 45m "));
		assertEquals(120, SettingsView.parseMinutes("2h"));
		assertEquals(80, SettingsView.parseMinutes("1h 20m"));
		assertEquals(80, SettingsView.parseMinutes("1H20"));
		assertEquals(0, SettingsView.parseMinutes("0"));
		for (String bad : new String[]{"", "soon", "-5", "49h", "1.5h", "99999999999"})
		{
			assertEquals(bad, -1, SettingsView.parseMinutes(bad));
		}
	}

	@Test
	public void theLoadoutEditorKeepsWhatItShows()
	{
		com.randommaxing.loadout.Loadout l = new com.randommaxing.loadout.Loadout("Herb run");
		l.getLinks().add("BONUS:HERB_RUN");
		l.put(952, "Spade", 1);
		l.put(5295, "Ranarr seed", 0);
		l.find(952).setNote("at the leprechaun");
		l.find(5295).setExact(true);
		l.setDisabled(true);
		assertEquals(l, new LoadoutEditor(l, x -> { }, () -> { }, () -> { }).read());
	}

	/** The fine-tuning options with their defaults, the way the plugin lists them. */
	static java.util.List<FineOption> fine(java.util.Map<String, Object> settings) throws Exception
	{
		RandomMaxingConfig defaults = new RandomMaxingConfig()
		{
		};
		java.util.List<Method> all = new java.util.ArrayList<>();
		for (Method m : RandomMaxingConfig.class.getMethods())
		{
			ConfigItem i = m.getAnnotation(ConfigItem.class);
			if (i != null && !i.section().isEmpty())
			{
				all.add(m);
			}
		}
		all.sort(java.util.Comparator.comparingInt(m -> m.getAnnotation(ConfigItem.class).position()));
		java.util.List<FineOption> out = new java.util.ArrayList<>();
		for (Method m : all)
		{
			ConfigItem i = m.getAnnotation(ConfigItem.class);
			net.runelite.client.config.Range r = m.getAnnotation(net.runelite.client.config.Range.class);
			settings.put(i.keyName(), m.invoke(defaults));
			out.add(new FineOption(i.section(), i.keyName(), i.name(), i.description(), r == null ? 0 : r.min(), r == null ? Integer.MAX_VALUE : r.max()));
		}
		return out;
	}

	@Test
	public void everySettingIsInThePanel() throws Exception
	{
		java.util.Set<String> shown = new java.util.TreeSet<>();
		for (Method m : RandomMaxingConfig.class.getMethods())
		{
			ConfigItem i = m.getAnnotation(ConfigItem.class);
			if (i != null && !i.hidden())
			{
				shown.add(i.keyName());
			}
		}
		assertEquals("RuneLite's page only points to the panel", new java.util.TreeSet<>(java.util.Arrays.asList("openSettingsTab", "settingsNote")), shown);

		java.util.Map<String, Object> settings = new java.util.HashMap<>();
		java.util.List<FineOption> fine = fine(settings);
		assertEquals(56, fine.size());
		for (FineOption o : fine)
		{
			assertEquals(o.key, true, SettingsView.FINE.containsKey(o.section));
			Object v = settings.get(o.key);
			assertEquals(o.key + " has a control", true, v instanceof Boolean || v instanceof Integer || v instanceof String || v instanceof Enum
				|| o.key.equals("mixPathways"));
			assertEquals(o.key + " lists every choice", true, !(v instanceof Enum) || SettingsView.choices(v).length == v.getClass().getEnumConstants().length);
			assertEquals(o.key + " default in range", true, !(v instanceof Integer) || ((Integer) v >= o.min && (Integer) v <= o.max));
		}
	}

	@Test
	public void fineTuningSavesWhatYouChange() throws Exception
	{
		SettingsView view = new SettingsView(() -> { });
		java.util.Map<String, Object> saved = new java.util.HashMap<>();
		view.setActions(new SettingsActions()
		{
			@Override
			public void set(String key, Object value)
			{
				saved.put(key, value);
			}
		});
		PanelSnapshot snap = PanelSnapshot.loggedOut();
		snap.fine = fine(snap.settings);
		view.update(snap);
		java.util.List<java.awt.Component> all = new java.util.ArrayList<>();
		collect(view, all);
		int changed = 0;
		for (java.awt.Component c : all)
		{
			if (c instanceof javax.swing.JSpinner)
			{
				javax.swing.JSpinner sp = (javax.swing.JSpinner) c;
				sp.setValue(sp.getNextValue() == null ? sp.getPreviousValue() : sp.getNextValue());
				changed++;
			}
		}
		assertEquals("every number saves", changed, saved.size());
		assertEquals(2, saved.get("minLevels"));
	}

	private static void collect(java.awt.Container c, java.util.List<java.awt.Component> out)
	{
		for (java.awt.Component child : c.getComponents())
		{
			out.add(child);
			if (child instanceof java.awt.Container)
			{
				collect((java.awt.Container) child, out);
			}
		}
	}
}
