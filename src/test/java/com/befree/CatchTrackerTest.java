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

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CatchTrackerTest
{
	private final CatchTracker tracker = new CatchTracker();
	private boolean there = true;

	private int finished(int tick, boolean busy)
	{
		return tracker.takeFinished(tick, busy, index -> there).size();
	}

	@Test
	public void waitsForThePlayerAndTheGamesOwn()
	{
		tracker.caught(Species.RUBY_HARVEST, 7, 10);
		assertEquals(0, finished(10, false));
		assertEquals("Both", 0, finished(11, true));
		assertEquals("The game's own is still there", 0, finished(12, false));
		there = false;
		assertEquals("Still catching it", 0, finished(13, true));
		assertEquals(1, finished(14, false));
		assertEquals("Only once", 0, finished(15, false));
	}

	@Test
	public void doesNotWaitForever()
	{
		tracker.caught(Species.RUBY_HARVEST, 7, 10);
		assertEquals(0, finished(20, true));
		assertEquals(1, finished(21, true));
	}

	@Test
	public void waitsForThePlayerAloneIfTheButterflyIsNotKnown()
	{
		tracker.caught(Species.MOONLIGHT_MOTH, CatchTracker.UNKNOWN, 10);
		assertEquals(0, finished(11, true));
		assertTrue(there);
		assertEquals(1, finished(12, false));
	}

	@Test
	public void oneLetOutOfAJarIsNotAlsoACatch()
	{
		tracker.caught(Species.SUNLIGHT_MOTH, CatchTracker.UNKNOWN, 10);
		tracker.releasedFromJar(Species.SUNLIGHT_MOTH, 10);
		assertEquals("Said before the jar went", 0, finished(30, false));

		tracker.releasedFromJar(Species.SUNLIGHT_MOTH, 40);
		tracker.caught(Species.SUNLIGHT_MOTH, CatchTracker.UNKNOWN, 40);
		assertEquals("Said after", 0, finished(60, false));

		tracker.caught(Species.SUNLIGHT_MOTH, CatchTracker.UNKNOWN, 70);
		assertEquals("A real catch later on", 1, finished(71, false));
	}
}
