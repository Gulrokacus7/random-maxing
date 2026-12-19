package com.randommaxing.loadout;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One item in a loadout. The id is always the normal item: never a note or a bank placeholder. */
@Data
@NoArgsConstructor
public class LoadoutItem
{
	private int id;
	private String name;
	/** How many to bring; 0 = any amount. */
	private int quantity;
	/** Only this exact item counts. Off: other charges or doses of it count too. */
	private boolean exact;
	private String note;
	/** Where it goes in the bank view, counted from 0; -1 = the first free spot. */
	private int spot = -1;
	/** More spots it shows in, like food that fills an inventory; null = none. The amount is for all of them. */
	private List<Integer> also;

	public LoadoutItem(int id, String name, int quantity)
	{
		this.id = id;
		this.name = name;
		this.quantity = Math.max(0, quantity);
	}

	public LoadoutItem copy()
	{
		LoadoutItem i = new LoadoutItem(id, name, quantity);
		i.exact = exact;
		i.note = note;
		i.spot = spot;
		i.also = also == null ? null : new ArrayList<>(also);
		return i;
	}
}
