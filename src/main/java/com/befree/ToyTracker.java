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

import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;

/**
 * Follows the clockwork toys the player lets go of. The game has one run about until it is caught
 * again or winds down, so it is only free once the game's own has gone, and was not caught.
 */
class ToyTracker
{
	private static final Map<Integer, Species> TOYS = ImmutableMap.<Integer, Species>builder()
		.put(NpcID.POH_TOY_SOLDIER_0OP, Species.TOY_SOLDIER)
		.put(NpcID.POH_TOY_SOLDIER_1OP, Species.TOY_SOLDIER)
		.put(NpcID.POH_TOY_DOLL_0OP, Species.TOY_DOLL)
		.put(NpcID.POH_TOY_DOLL_1OP, Species.TOY_DOLL)
		.put(NpcID.POH_TOY_MOUSE_0OP, Species.TOY_MOUSE)
		.put(NpcID.POH_TOY_MOUSE_1OP, Species.TOY_MOUSE)
		.build();

	private static final Map<Species, Integer> UNWOUND = ImmutableMap.of(
		Species.TOY_SOLDIER, ItemID.POH_TOY_SOLDIER_UNWOUND,
		Species.TOY_DOLL, ItemID.POH_TOY_DOLL_UNWOUND,
		Species.TOY_MOUSE, ItemID.POH_TOY_MOUSE_UNWOUND);

	/** How near the player, and how near in time to the release, the game's toy turns up. */
	private static final int NEAR_TILES = 3;
	private static final int APPEAR_TICKS = 5;

	/** How far apart a toy leaving the world and reaching the inventory can be. */
	private static final int CATCH_TICKS = 2;

	/**
	 * How long one that went out of view is taken to be running still. Nothing tells of its end, and
	 * the player may yet come back to it.
	 */
	private static final int LOST_TICKS = 100;

	private static final class Toy
	{
		private int index;
		private boolean lost;
		private Species species;
		private WorldPoint tile;
		private int appeared;
		private boolean gone;
		private int goneAt;
	}

	private static final class Release
	{
		private Species species;
		private WorldPoint tile;
		private int tick;
		/** The game's toy, once it is known which one that is. */
		private Toy toy;
	}

	/** A toy that is now free, and where. */
	@Value
	static class Freed
	{
		Species species;
		WorldPoint tile;
	}

	private final Map<Integer, Toy> toys = new HashMap<>();
	private final List<Release> releases = new ArrayList<>();
	private final Map<Species, Integer> held = new EnumMap<>(Species.class);
	private final Map<Species, List<Integer>> gained = new EnumMap<>(Species.class);

	void spawned(int index, int npcId, WorldPoint tile, int tick)
	{
		Species species = TOYS.get(npcId);
		if (species != null)
		{
			for (Release release : releases)
			{
				Toy known = release.toy;
				if (known != null && known.lost && known.index == index && known.species == species)
				{
					// Back in view.
					known.lost = false;
					toys.put(index, known);
					return;
				}
			}
			Toy toy = new Toy();
			toy.index = index;
			toy.species = species;
			toy.tile = tile;
			toy.appeared = tick;
			toys.put(index, toy);
		}
	}

	/** @param inView whether it was near enough to be seen, so that it really is gone */
	void despawned(int index, WorldPoint tile, boolean inView, int tick)
	{
		Toy toy = toys.remove(index);
		if (toy != null)
		{
			toy.tile = tile;
			toy.gone = inView;
			toy.lost = !inView;
			toy.goneAt = tick;
		}
	}

	void released(Species species, WorldPoint tile, int tick)
	{
		Release release = new Release();
		release.species = species;
		release.tile = tile;
		release.tick = tick;
		releases.add(release);
		match(release);
	}

	/** Notes toys coming back to the inventory, wound up or not. Winding one changes nothing. */
	void inventoryChanged(IntUnaryOperator count, int tick)
	{
		for (Map.Entry<Species, Integer> toy : UNWOUND.entrySet())
		{
			int now = count.applyAsInt(toy.getValue()) + count.applyAsInt(toy.getKey().getItemId());
			Integer before = held.put(toy.getKey(), now);
			for (int i = 0; before != null && i < now - before; i++)
			{
				gained.computeIfAbsent(toy.getKey(), species -> new ArrayList<>()).add(tick);
			}
		}
	}

	/** @return the toys that are free as of this tick */
	List<Freed> takeFreed(int tick)
	{
		List<Freed> freed = new ArrayList<>();
		for (Iterator<Release> waiting = releases.iterator(); waiting.hasNext(); )
		{
			Release release = waiting.next();
			if (release.toy == null && !match(release))
			{
				if (tick > release.tick + APPEAR_TICKS)
				{
					// The game's own never showed up, so there is nothing to wait for.
					waiting.remove();
					freed.add(new Freed(release.species, release.tile));
				}
			}
			else if (release.toy.lost && tick > release.toy.goneAt + LOST_TICKS)
			{
				waiting.remove();
				freed.add(new Freed(release.species, release.toy.tile));
			}
			else if (release.toy.gone && tick > release.toy.goneAt + CATCH_TICKS)
			{
				waiting.remove();
				if (!wasCaught(release.toy))
				{
					freed.add(new Freed(release.species, release.toy.tile));
				}
			}
		}
		if (releases.isEmpty())
		{
			gained.clear();
		}
		return freed;
	}

	/** @return every toy still running about, now that there is no more watching them */
	List<Freed> takeAll()
	{
		List<Freed> freed = new ArrayList<>();
		for (Release release : releases)
		{
			if (release.toy == null || !release.toy.gone || !wasCaught(release.toy))
			{
				freed.add(new Freed(release.species, release.toy == null ? release.tile : release.toy.tile));
			}
		}
		clear();
		return freed;
	}

	void clear()
	{
		toys.clear();
		releases.clear();
		held.clear();
		gained.clear();
	}

	private boolean match(Release release)
	{
		for (Toy toy : toys.values())
		{
			if (toy.species == release.species && Math.abs(toy.appeared - release.tick) <= APPEAR_TICKS
				&& toy.tile.distanceTo(release.tile) <= NEAR_TILES
				&& releases.stream().noneMatch(other -> other.toy == toy))
			{
				release.toy = toy;
				return true;
			}
		}
		return false;
	}

	/** Each toy that came back accounts for one that went. */
	private boolean wasCaught(Toy toy)
	{
		List<Integer> ticks = gained.get(toy.species);
		if (ticks != null)
		{
			for (Integer tick : ticks)
			{
				if (Math.abs(tick - toy.goneAt) <= CATCH_TICKS)
				{
					ticks.remove(tick);
					return true;
				}
			}
		}
		return false;
	}
}
