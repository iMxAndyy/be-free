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

import com.google.gson.Gson;
import java.util.Collections;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CreatureStoreTest
{
	private final CreatureStore store = new CreatureStore(new Gson());

	@Test
	public void aCreatureComesBackAsItWas()
	{
		WorldPoint tile = new WorldPoint(3536, 3450, 0);
		LifeStory story = new LifeStory();
		story.setReleasedAt(1_000L);
		story.walked(77);
		story.dodgedTrap();
		RoamingCreature lizard = new RoamingCreature(42L, Species.SWAMP_LIZARD, Temperament.SCARED, tile, 512, story);
		lizard.setName("Aggie");

		List<CreatureStore.SavedCreature> saved =
			store.deserialise(store.serialise(Collections.singletonList(lizard), Collections.emptyList()));
		assertEquals(1, saved.size());

		RoamingCreature back = store.revive(saved.get(0));
		assertEquals(42L, back.getId());
		assertEquals(Species.SWAMP_LIZARD, back.getSpecies());
		assertEquals(Temperament.SCARED, back.getTemperament());
		assertEquals(tile, back.currentTile());
		assertEquals(512, back.getOrientation());
		assertEquals(story, back.getStory());
		assertEquals("Aggie", back.getName());
	}

	@Test
	public void creaturesSavedBeforeStoriesWereKeptStillLoad()
	{
		RoamingCreature back = store.revive(store.deserialise(
			"[{\"id\":7,\"species\":\"SWAMP_LIZARD\",\"temperament\":\"SCARED\",\"x\":3537,\"y\":3449}]").get(0));
		assertEquals(new LifeStory(), back.getStory());
		assertNull("To be given one", back.getName());
	}

	@Test
	public void creaturesFromANewerVersionAreKept()
	{
		List<CreatureStore.SavedCreature> saved =
			store.deserialise("[{\"id\":7,\"species\":\"DRAGON\",\"temperament\":\"GRUMPY\",\"x\":3200,\"y\":3200}]");
		assertNull(store.revive(saved.get(0)));

		List<CreatureStore.SavedCreature> again =
			store.deserialise(store.serialise(Collections.emptyList(), saved));
		assertEquals(saved, again);
	}

	@Test
	public void nothingSavedOrNonsenseSavedIsNoCreatures()
	{
		assertTrue(store.deserialise(null).isEmpty());
		assertTrue(store.deserialise("").isEmpty());
		assertTrue(store.deserialise("[null]").isEmpty());
		assertTrue(store.deserialise("{not valid").isEmpty());
	}
}
