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

import com.google.common.collect.ImmutableSet;
import java.util.HashSet;
import java.util.Set;
import javax.inject.Singleton;
import net.runelite.api.GameObject;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;

/** Keeps track of the net traps in view that are set and waiting, whoever they belong to. */
@Singleton
class TrapWatcher
{
	private static final Set<Integer> SET_TRAPS = ImmutableSet.of(
		ObjectID.HUNTING_SAPLING_NET_SET_SWAMP,
		ObjectID.HUNTING_SAPLING_NET_SET_ORANGE,
		ObjectID.HUNTING_SAPLING_NET_SET_RED,
		ObjectID.HUNTING_SAPLING_NET_SET_BLACK,
		ObjectID.HUNTING_SAPLING_NET_SET_MOUNTAIN
	);

	private final Set<WorldPoint> traps = new HashSet<>();

	void spawned(GameObject object)
	{
		if (SET_TRAPS.contains(object.getId()))
		{
			traps.add(object.getWorldLocation());
		}
	}

	void despawned(GameObject object)
	{
		if (SET_TRAPS.contains(object.getId()))
		{
			traps.remove(object.getWorldLocation());
		}
	}

	/** Finds the traps already there, once, for when the plugin is turned on in the middle of things. */
	void scan(Scene scene)
	{
		traps.clear();
		for (Tile[][] plane : scene.getTiles())
		{
			for (Tile[] column : plane)
			{
				for (Tile tile : column)
				{
					if (tile == null)
					{
						continue;
					}
					for (GameObject object : tile.getGameObjects())
					{
						if (object != null)
						{
							spawned(object);
						}
					}
				}
			}
		}
	}

	void clear()
	{
		traps.clear();
	}

	boolean isSet(WorldPoint trap)
	{
		return traps.contains(trap);
	}

	/** @return the nearest set trap within reach of a tile, or null */
	WorldPoint nearest(int x, int y, int plane, int reach)
	{
		WorldPoint nearest = null;
		int best = reach + 1;
		for (WorldPoint trap : traps)
		{
			int distance = WorldLayout.span(trap.getX() - x, trap.getY() - y);
			if (trap.getPlane() == plane && distance < best)
			{
				nearest = trap;
				best = distance;
			}
		}
		return nearest;
	}
}
