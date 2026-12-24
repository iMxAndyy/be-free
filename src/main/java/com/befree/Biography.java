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

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.runelite.api.coords.WorldPoint;

/** Puts a creature's life story into words. */
final class Biography
{
	private static final String UNKNOWN = "Unknown";

	private Biography()
	{
	}

	/** @return what to call each fact, and the fact, in the order they are shown */
	static Map<String, String> of(RoamingCreature creature, PlaceNames places, long now)
	{
		LifeStory story = creature.getStory();
		boolean noted = story.getReleasedAt() > 0;
		Map<String, String> facts = new LinkedHashMap<>();
		facts.put("Type", creature.getSpecies().getName());
		facts.put("Temperament", creature.getTemperament().getLabel());
		facts.put("Free for", noted ? age(now - story.getReleasedAt()) : UNKNOWN);
		facts.put("Released", noted ? places.describe(
			new WorldPoint(story.getReleasedX(), story.getReleasedY(), story.getReleasedPlane())) : UNKNOWN);
		facts.put("Travelled", count(story.getTilesWalked(), "tile"));
		facts.put("Obstacles crossed", number(story.getObstaclesCrossed()));
		String dodged = creature.getSpecies().getKind().getDodgedLabel();
		if (dodged != null)
		{
			facts.put(dodged, number(story.getTrapsDodged()));
		}
		if (creature.getTemperament() == Temperament.SCARED)
		{
			facts.put("Ran from you", count(story.getEscapes(), "time"));
		}
		else if (creature.getTemperament() == Temperament.FRIENDLY)
		{
			facts.put("Visited you", count(story.getVisits(), "time"));
		}
		return facts;
	}

	/** The two largest units that matter: days and hours, hours and minutes, or minutes alone. */
	static String age(long millis)
	{
		long minutes = TimeUnit.MILLISECONDS.toMinutes(Math.max(0, millis));
		long hours = minutes / 60;
		long days = hours / 24;
		if (days > 0)
		{
			return joined(count(days, "day"), hours % 24, "hour");
		}
		if (hours > 0)
		{
			return joined(count(hours, "hour"), minutes % 60, "minute");
		}
		return minutes > 0 ? count(minutes, "minute") : "Moments";
	}

	private static String joined(String first, long rest, String unit)
	{
		return rest == 0 ? first : first + ", " + count(rest, unit);
	}

	private static String count(long amount, String unit)
	{
		return number(amount) + " " + unit + (amount == 1 ? "" : "s");
	}

	private static String number(long amount)
	{
		return String.format(Locale.ENGLISH, "%,d", amount);
	}
}
