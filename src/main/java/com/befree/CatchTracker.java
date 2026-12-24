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
import java.util.Iterator;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Butterflies caught with no jar to keep them in. The game says so as the catch begins, so each waits
 * until the game's own is gone and the player has finished, and there are never two of it.
 */
class CatchTracker
{
	/** The butterfly caught is not known, so only the player's part is waited for. */
	static final int UNKNOWN = -1;

	/** However long the player goes on moving, it is free after this many ticks. */
	private static final int MOST_TICKS = 10;

	private static final class Catch
	{
		private Species species;
		private int npcIndex;
		private int tick;
	}

	private final List<Catch> catches = new ArrayList<>();

	void caught(Species species, int npcIndex, int tick)
	{
		Catch one = new Catch();
		one.species = species;
		one.npcIndex = npcIndex;
		one.tick = tick;
		catches.add(one);
	}

	/**
	 * @param busy whether the player is still going through the motions
	 * @param stillThere whether the game's butterfly with this index is still in the world
	 * @return those to set free now
	 */
	List<Species> takeFinished(int tick, boolean busy, IntPredicate stillThere)
	{
		List<Species> finished = new ArrayList<>();
		for (Iterator<Catch> waiting = catches.iterator(); waiting.hasNext(); )
		{
			Catch one = waiting.next();
			boolean over = tick > one.tick && !busy && (one.npcIndex == UNKNOWN || !stillThere.test(one.npcIndex));
			if (over || tick > one.tick + MOST_TICKS)
			{
				waiting.remove();
				finished.add(one.species);
			}
		}
		return finished;
	}

	void clear()
	{
		catches.clear();
	}
}
