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

import java.util.Arrays;
import java.util.Collections;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ReleaseTrackerTest
{
	private static final int LIZARD = ItemID.GREEN_SALAMANDER;
	private static final int TECU = ItemID.MOUNTAIN_SALAMANDER;

	private final ReleaseTracker tracker = new ReleaseTracker();
	private int held = 5;

	private void click(String option, int itemId, int tick)
	{
		tracker.clicked(option, itemId, id -> held, tick);
	}

	private int changed(int nowHeld, int tick)
	{
		held = nowHeld;
		return tracker.inventoryChanged(id -> held, tick).size();
	}

	@Test
	public void releasingOneSetsOneFree()
	{
		click("Release", LIZARD, 1);
		held = 4;
		assertEquals(Collections.singletonList(Species.SWAMP_LIZARD), tracker.inventoryChanged(id -> held, 2));
		assertEquals("Losing another without a click is not a release", 0, changed(3, 3));
	}

	@Test
	public void quickClicksAllCountHoweverTheInventoryCatchesUp()
	{
		click("Release", LIZARD, 1);
		click("Release", LIZARD, 1);
		click("Release", LIZARD, 2);
		assertEquals(1, changed(4, 2));
		assertEquals(2, changed(2, 3));
		assertEquals(0, changed(1, 4));
	}

	@Test
	public void catchingAnotherBeforeTheReleaseLandsDoesNotHideIt()
	{
		click("Release", LIZARD, 1);
		assertEquals(0, changed(6, 2));
		assertEquals(1, changed(5, 3));
	}

	@Test
	public void droppingOrBankingIsNotSettingFree()
	{
		click("Release", TECU, 1);
		click("Drop", TECU, 5);
		assertEquals(0, changed(4, 6));

		click("Release", TECU, 10);
		click("Deposit inventory", -1, 15);
		assertEquals(0, changed(0, 16));
	}

	@Test
	public void otherItemsLeavingDoNotCount()
	{
		click("Release", ItemID.COINS, 1);
		click("Drop", LIZARD, 1);
		assertEquals(0, changed(4, 2));
	}

	@Test
	public void aReleaseThatAsksFirstIsWaitedForLonger()
	{
		click("Release", LIZARD, 1);
		assertEquals(0, changed(4, 30));

		click("Release", TECU, 31);
		held = 3;
		assertEquals(Collections.singletonList(Species.TECU_SALAMANDER),
			tracker.inventoryChanged(id -> held, 61));
	}

	@Test
	public void everySpeciesIsFoundByItsItemAndName()
	{
		for (Species species : Arrays.asList(Species.values()))
		{
			assertEquals(species, Species.forItem(species.getItemId()));
			assertEquals(species, Species.forName(species.name()));
		}
	}

	@Test
	public void butterfliesCaughtWithoutAJarAreSetFree()
	{
		assertEquals(Species.RUBY_HARVEST,
			ReleaseTracker.caughtAndReleased("You catch and release the ruby harvest butterfly."));
		assertEquals(Species.SUNLIGHT_MOTH, ReleaseTracker.caughtAndReleased("You release the sunlight moth."));
		assertEquals(Species.MOONLIGHT_MOTH, ReleaseTracker.caughtAndReleased("You release the moonlight moth."));
		assertNull(ReleaseTracker.caughtAndReleased("You release the salamander and it darts away."));
		assertNull(ReleaseTracker.caughtAndReleased("You catch the ruby harvest butterfly."));
		assertNull(ReleaseTracker.caughtAndReleased("You catch and release the swamp lizard."));
	}

	@Test
	public void letveksGoWhenShooedOrFed()
	{
		held = 1;
		click("Release", ItemID.LETVEK_IN_A_BUCKET, 1);
		assertEquals(1, changed(0, 2));

		held = 1;
		click("Use", ItemID.LETVEK_IN_A_BUCKET, 10);
		assertEquals("After the game asks", 1, changed(0, 30));

		held = 1;
		click("Use", LIZARD, 40);
		assertEquals("Only letveks", 0, changed(0, 41));
	}
}
