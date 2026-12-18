package com.randommaxing.ui;

import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.ImageIcon;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.util.ImageUtil;

/** Caches skill icons (normal, small, and dimmed) so rebuilding the panel stays cheap. */
final class SkillIcons
{
	private final SkillIconManager manager;
	private final Map<Skill, ImageIcon> large = new EnumMap<>(Skill.class);
	private final Map<Skill, ImageIcon> small = new EnumMap<>(Skill.class);
	private final Map<Skill, ImageIcon> dim = new EnumMap<>(Skill.class);

	SkillIcons(SkillIconManager manager)
	{
		this.manager = manager;
	}

	ImageIcon large(Skill skill)
	{
		return large.computeIfAbsent(skill, s -> icon(manager.getSkillImage(s, false)));
	}

	ImageIcon small(Skill skill)
	{
		return small.computeIfAbsent(skill, s -> icon(manager.getSkillImage(s, true)));
	}

	/** Small icon, greyed out and faded, for maxed-out-of-pool or disabled skills. */
	ImageIcon dim(Skill skill)
	{
		return dim.computeIfAbsent(skill, s ->
		{
			BufferedImage img = manager.getSkillImage(s, true);
			return img == null ? new ImageIcon() : new ImageIcon(ImageUtil.alphaOffset(ImageUtil.grayscaleImage(img), 0.45f));
		});
	}

	private static ImageIcon icon(BufferedImage img)
	{
		return img == null ? new ImageIcon() : new ImageIcon(img);
	}
}
