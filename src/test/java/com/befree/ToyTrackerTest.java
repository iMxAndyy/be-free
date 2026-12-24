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

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ToyTrackerTest
{
	private static final WorldPoint PLAYER = new WorldPoint(3222, 3218, 0);
	private static final WorldPoint BESIDE = new WorldPoint(3223, 3218, 0);
	private static final WorldPoint LATER = new WorldPoint(3228, 3220, 0);

	private final ToyTracker tracker = new ToyTracker();
	private final Map<Integer, Integer> held = new HashMap<>();

	private void holding(int itemId, int amount, int tick)
	{
		held.put(itemId, amount);
		tracker.inventoryChanged(id -> held.getOrDefault(id, 0), tick);
	}

	private void letGo(int tick)
	{
		holding(ItemID.POH_TOY_MOUSE_WOUND, 1, tick - 1);
		tracker.released(Species.TOY_MOUSE, PLAYER, tick);
		holding(ItemID.POH_TOY_MOUSE_WOUND, 0, tick);
	}

	@Test
	public void isFreeWhereTheGamesOwnWoundDown()
	{
		letGo(10);
		tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, BESIDE, 11);
		for (int tick = 10; tick < 60; tick++)
		{
			assertTrue("Still running", tracker.takeFreed(tick).isEmpty());
		}
		tracker.despawned(5, LATER, true, 60);
		assertTrue(tracker.takeFreed(61).isEmpty());
		assertEquals(Collections.singletonList(new ToyTracker.Freed(Species.TOY_MOUSE, LATER)), tracker.takeFreed(63));
		assertTrue("Only once", tracker.takeFreed(64).isEmpty());
	}

	@Test
	public void isNotFreeIfCaughtAgain()
	{
		for (int caughtItem : new int[]{ItemID.POH_TOY_MOUSE_UNWOUND, ItemID.POH_TOY_MOUSE_WOUND})
		{
			tracker.clear();
			held.clear();
			tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, BESIDE, 9);
			letGo(10);
			tracker.despawned(5, LATER, true, 20);
			holding(caughtItem, 1, 21);
			assertTrue(tracker.takeFreed(30).isEmpty());
			assertTrue(tracker.takeAll().isEmpty());
		}
	}

	@Test
	public void ofTwoTheOneNotCaughtIsFree()
	{
		letGo(10);
		tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, BESIDE, 10);
		tracker.takeFreed(11);
		letGo(12);
		tracker.spawned(6, NpcID.POH_TOY_MOUSE_1OP, PLAYER, 12);
		tracker.takeFreed(13);
		tracker.despawned(5, BESIDE, true, 30);
		holding(ItemID.POH_TOY_MOUSE_UNWOUND, 1, 30);
		assertTrue(tracker.takeFreed(33).isEmpty());
		tracker.despawned(6, LATER, true, 40);
		assertEquals(1, tracker.takeFreed(43).size());
	}

	@Test
	public void someoneElsesToyIsNotOurs()
	{
		tracker.spawned(5, NpcID.POH_TOY_SOLDIER_1OP, BESIDE, 10);
		tracker.despawned(5, BESIDE, true, 20);
		assertTrue(tracker.takeFreed(30).isEmpty());
	}

	@Test
	public void isFreeAnywayIfTheGamesOwnIsNeverSeen()
	{
		letGo(10);
		assertTrue(tracker.takeFreed(12).isEmpty());
		assertEquals(Collections.singletonList(new ToyTracker.Freed(Species.TOY_MOUSE, PLAYER)), tracker.takeFreed(16));
	}

	@Test
	public void loggingOutLeavesItFree()
	{
		letGo(10);
		tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, BESIDE, 10);
		tracker.takeFreed(11);
		List<ToyTracker.Freed> freed = tracker.takeAll();
		assertEquals(1, freed.size());
		assertTrue(tracker.takeAll().isEmpty());
	}

	@Test
	public void goingOutOfViewIsNotTheEndOfIt()
	{
		letGo(10);
		tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, BESIDE, 10);
		tracker.takeFreed(11);
		tracker.despawned(5, LATER, false, 30);
		assertTrue(tracker.takeFreed(60).isEmpty());

		tracker.spawned(5, NpcID.POH_TOY_MOUSE_1OP, LATER, 61);
		assertTrue("Back in view, and still running", tracker.takeFreed(200).isEmpty());

		tracker.despawned(5, BESIDE, false, 201);
		assertTrue(tracker.takeFreed(300).isEmpty());
		assertEquals("Wound down by now, wherever it is", 1, tracker.takeFreed(302).size());
	}
}
