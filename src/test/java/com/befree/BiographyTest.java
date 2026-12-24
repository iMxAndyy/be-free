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

import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class BiographyTest
{
	private static final WorldPoint TILE = new WorldPoint(3222, 3218, 0);

	private static RoamingCreature creature(Temperament temperament, LifeStory story)
	{
		return new RoamingCreature(1L, Species.SWAMP_LIZARD, temperament, TILE, 0, story);
	}

	@Test
	public void agesReadNaturally()
	{
		assertEquals("Moments", Biography.age(-5));
		assertEquals("1 minute", Biography.age(TimeUnit.SECONDS.toMillis(61)));
		assertEquals("2 hours", Biography.age(TimeUnit.HOURS.toMillis(2)));
		assertEquals("1 hour, 5 minutes", Biography.age(TimeUnit.MINUTES.toMillis(65)));
		assertEquals("3 days, 1 hour", Biography.age(TimeUnit.HOURS.toMillis(73)));
	}

	@Test
	public void tellsTheStory()
	{
		PlaceNames places = new PlaceNames();
		places.load();
		LifeStory story = new LifeStory();
		story.setReleasedAt(1);
		story.setReleasedX(TILE.getX());
		story.setReleasedY(TILE.getY());
		story.walked(1234);
		story.escaped();

		Map<String, String> facts = Biography.of(creature(Temperament.SCARED, story), places, 2);
		assertEquals("Scared", facts.get("Temperament"));
		assertEquals("Lumbridge", facts.get("Released"));
		assertEquals("1,234 tiles", facts.get("Travelled"));
		assertEquals("1 time", facts.get("Ran from you"));
		assertFalse(facts.containsKey("Visited you"));
	}

	@Test
	public void admitsWhatWasNeverNoted()
	{
		Map<String, String> facts =
			Biography.of(creature(Temperament.INDIFFERENT, new LifeStory()), new PlaceNames(), 2);
		assertEquals("Unknown", facts.get("Free for"));
		assertEquals("Unknown", facts.get("Released"));
	}
}
