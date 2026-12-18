package com.randommaxing.engine;

import com.randommaxing.model.PointsState;

/**
 * Slayer-style points. Earned from objectives (with streak milestones like Slayer's every 10th/50th/
 * 100th task), bonus objectives, skilling clogs and pathway milestones; spent on streak-safe skips,
 * choosing the next skill and one-time unlocks.
 */
public final class PointsEngine
{
	public static final int OBJECTIVE = 10;
	public static final int BONUS = 15;
	public static final int BONUS_UNLOCKED = 25;
	public static final int SKILL_CLOG = 25;
	public static final int LOG_OBJECTIVE = 10;
	public static final int PATHWAY_MILESTONE = 100;

	public static final int SKIP_COST = 30;
	public static final int CHOOSE_NEXT_COST = 75;

	/** One-time purchases. */
	public enum Unlock
	{
		BIGGER_BONUSES("Bigger bonus payouts", 400, "Bonus objectives pay 25 points instead of 15");

		private final String title;
		private final int cost;
		private final String description;

		Unlock(String title, int cost, String description)
		{
			this.title = title;
			this.cost = cost;
			this.description = description;
		}

		public String getTitle()
		{
			return title;
		}

		public int getCost()
		{
			return cost;
		}

		public String getDescription()
		{
			return description;
		}
	}

	private PointsEngine()
	{
	}

	/** Points for completing an objective that brought the streak to {@code streak} (Slayer-style milestones). */
	public static int forObjective(int streak)
	{
		if (streak > 0)
		{
			if (streak % 1000 == 0)
			{
				return 500;
			}
			if (streak % 250 == 0)
			{
				return 350;
			}
			if (streak % 100 == 0)
			{
				return 250;
			}
			if (streak % 50 == 0)
			{
				return 150;
			}
			if (streak % 10 == 0)
			{
				return 50;
			}
		}
		return OBJECTIVE;
	}

	public static int forBonus(PointsState p)
	{
		return p.getUnlocks().contains(Unlock.BIGGER_BONUSES.name()) ? BONUS_UNLOCKED : BONUS;
	}

	public static void earn(PointsState p, int amount, String reason, long now)
	{
		if (amount <= 0)
		{
			return;
		}
		p.setBalance(p.getBalance() + amount);
		p.setEarned(p.getEarned() + amount);
		record(p, amount, reason, now);
	}

	/** Spends if the balance allows; false (nothing changes) otherwise. */
	public static boolean spend(PointsState p, int cost, String reason, long now)
	{
		if (cost < 0 || p.getBalance() < cost)
		{
			return false;
		}
		p.setBalance(p.getBalance() - cost);
		p.setSpent(p.getSpent() + cost);
		record(p, -cost, reason, now);
		return true;
	}

	public static void refund(PointsState p, int amount, String reason, long now)
	{
		p.setBalance(p.getBalance() + amount);
		p.setSpent(Math.max(0, p.getSpent() - amount));
		record(p, amount, reason, now);
	}

	public static boolean buy(PointsState p, Unlock u, long now)
	{
		if (p.getUnlocks().contains(u.name()) || !spend(p, u.getCost(), "Unlock: " + u.getTitle(), now))
		{
			return false;
		}
		p.getUnlocks().add(u.name());
		return true;
	}

	private static void record(PointsState p, int amount, String reason, long now)
	{
		p.getLog().add(new PointsState.PointsEntry(now, amount, reason));
		while (p.getLog().size() > PointsState.LOG_LIMIT)
		{
			p.getLog().remove(0);
		}
	}
}
