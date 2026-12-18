package com.randommaxing.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Slayer-style points: balance, totals, unlocks, a chosen next skill and recent transactions. */
public class PointsState
{
	public static final int LOG_LIMIT = 30;

	private int balance;
	private int earned;
	private int spent;
	private Set<String> unlocks = new HashSet<>();
	/** Skill name for the next objective, bought with points; null = none. */
	private String chosenNext;
	private List<PointsEntry> log = new ArrayList<>();

	public int getBalance()
	{
		return balance;
	}

	public void setBalance(int balance)
	{
		this.balance = balance;
	}

	public int getEarned()
	{
		return earned;
	}

	public void setEarned(int earned)
	{
		this.earned = earned;
	}

	public int getSpent()
	{
		return spent;
	}

	public void setSpent(int spent)
	{
		this.spent = spent;
	}

	public Set<String> getUnlocks()
	{
		if (unlocks == null)
		{
			unlocks = new HashSet<>();
		}
		return unlocks;
	}

	public String getChosenNext()
	{
		return chosenNext;
	}

	public void setChosenNext(String chosenNext)
	{
		this.chosenNext = chosenNext;
	}

	public List<PointsEntry> getLog()
	{
		if (log == null)
		{
			log = new ArrayList<>();
		}
		return log;
	}

	/** One earn (+) or spend (-). */
	public static class PointsEntry
	{
		private long at;
		private int amount;
		private String reason;

		public PointsEntry()
		{
		}

		public PointsEntry(long at, int amount, String reason)
		{
			this.at = at;
			this.amount = amount;
			this.reason = reason;
		}

		public long getAt()
		{
			return at;
		}

		public int getAmount()
		{
			return amount;
		}

		public String getReason()
		{
			return reason;
		}
	}
}
