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
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;

/** Turns the free creatures into text for the player's saved settings, and back. */
@Slf4j
@Singleton
class CreatureStore
{
	private static final Type LIST_TYPE = new TypeToken<List<SavedCreature>>()
	{
	}.getType();

	private final Gson gson;

	@Inject
	CreatureStore(Gson gson)
	{
		this.gson = gson;
	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class SavedCreature
	{
		private long id;
		private String species;
		private String temperament;
		private int x;
		private int y;
		private int plane;
		private int orientation;
		private LifeStory story;
		private String name;
	}

	/** @param unknown saved creatures this version could not read, written back as they were */
	String serialise(List<RoamingCreature> creatures, List<SavedCreature> unknown)
	{
		List<SavedCreature> saved = new ArrayList<>(creatures.size() + unknown.size());
		for (RoamingCreature creature : creatures)
		{
			WorldPoint tile = creature.saveTile();
			saved.add(new SavedCreature(
				creature.getId(),
				creature.getSpecies().name(),
				creature.getTemperament().name(),
				tile.getX(),
				tile.getY(),
				tile.getPlane(),
				creature.getOrientation(),
				creature.getStory(),
				creature.getName()
			));
		}
		saved.addAll(unknown);
		return gson.toJson(saved, LIST_TYPE);
	}

	List<SavedCreature> deserialise(String json)
	{
		List<SavedCreature> creatures = new ArrayList<>();
		if (json == null || json.isEmpty())
		{
			return creatures;
		}
		try
		{
			List<SavedCreature> parsed = gson.fromJson(json, LIST_TYPE);
			if (parsed != null)
			{
				for (SavedCreature saved : parsed)
				{
					if (saved != null)
					{
						creatures.add(saved);
					}
				}
			}
		}
		catch (JsonParseException e)
		{
			log.warn("Could not read the saved creatures; starting afresh", e);
		}
		return creatures;
	}

	/** @return the creature, or null if this version does not know its species */
	RoamingCreature revive(SavedCreature saved)
	{
		Species species = Species.forName(saved.getSpecies());
		if (species == null)
		{
			return null;
		}
		RoamingCreature creature = new RoamingCreature(
			saved.getId(),
			species,
			Temperament.forName(saved.getTemperament()),
			new WorldPoint(saved.getX(), saved.getY(), saved.getPlane()),
			saved.getOrientation(),
			saved.getStory() == null ? new LifeStory() : saved.getStory()
		);
		creature.setName(saved.getName());
		return creature;
	}
}
