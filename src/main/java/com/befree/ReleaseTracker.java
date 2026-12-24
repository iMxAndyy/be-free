/*
 * Copyright (c) 2026, iMxAndyy
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.befree;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out when a creature has really been released: its Release option was clicked, and then it
 * left the inventory. The click alone is not enough, as the game can refuse it or ask first.
 */
class ReleaseTracker
{
	private static final String DEPOSIT = "Deposit";

	/** What the game says when a butterfly is caught with no jar to keep it in. For moths it leaves out the catching. */
	private static final Pattern CAUGHT_AND_RELEASED =
		Pattern.compile("You (?:catch and )?release the (.+?)(?: butterfly)?\\.", Pattern.CASE_INSENSITIVE);

	/** How long after a click the item can still leave, in ticks. */
	private static final int WAIT_TICKS = 10;
	private static final int CONFIRMED_WAIT_TICKS = 50;

	private final Map<Species, Pending> pending = new EnumMap<>(Species.class);

	private static final class Pending
	{
		private int clicks;
		private int held;
		private int expires;
	}

	/** @return the butterfly or moth this game message says was let straight go, or null if it is about something else */
	static Species caughtAndReleased(String message)
	{
		Matcher matcher = CAUGHT_AND_RELEASED.matcher(message);
		if (matcher.matches())
		{
			for (Species species : Species.values())
			{
				if (species.getKind() == Kind.BUTTERFLY && species.getName().equalsIgnoreCase(matcher.group(1)))
				{
					return species;
				}
			}
		}
		return null;
	}

	/**
	 * @param itemId the item clicked, or -1 if the click was not on an item
	 * @param held how many of an item, by id, are in the inventory
	 */
	void clicked(String option, int itemId, IntUnaryOperator held, int tick)
	{
		if (option == null)
		{
			return;
		}
		if (option.startsWith(DEPOSIT))
		{
			pending.clear();
			return;
		}
		Species species = Species.forItem(itemId);
		if (species == null)
		{
			return;
		}
		if (!species.isFreedBy(option))
		{
			// Dropping or wielding it instead: that is not setting it free.
			pending.remove(species);
			return;
		}
		Pending waiting = pending.get(species);
		if (waiting == null || tick > waiting.expires)
		{
			waiting = new Pending();
			waiting.held = held.applyAsInt(itemId);
			pending.put(species, waiting);
		}
		waiting.clicks++;
		waiting.expires = tick + (species.isConfirmedFirst() ? CONFIRMED_WAIT_TICKS : WAIT_TICKS);
	}

	/** @return the creatures set free by this inventory change, one entry each */
	List<Species> inventoryChanged(IntUnaryOperator held, int tick)
	{
		List<Species> released = new ArrayList<>();
		Iterator<Map.Entry<Species, Pending>> waiting = pending.entrySet().iterator();
		while (waiting.hasNext())
		{
			Map.Entry<Species, Pending> entry = waiting.next();
			Pending clicked = entry.getValue();
			if (tick > clicked.expires)
			{
				waiting.remove();
				continue;
			}
			int now = held.applyAsInt(entry.getKey().getItemId());
			int gone = clicked.held - now;
			clicked.held = now;
			for (int i = 0; i < gone; i++)
			{
				released.add(entry.getKey());
			}
			clicked.clicks -= Math.max(0, gone);
			if (clicked.clicks <= 0)
			{
				waiting.remove();
			}
		}
		return released;
	}

	void clear()
	{
		pending.clear();
	}
}
