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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/** Names for creatures: those of the people of Gielinor, as collected by Golems Don't Die. */
@Slf4j
@Singleton
class CreatureNames
{
	private static final String FILE = "names.gz";
	private static final String FALLBACK = "Lizzie";

	/** Lines that turned out not to be names. */
	private static final String STRUCK_OUT = "#";

	/** After this many names already in use, sharing one is fine. */
	private static final int MOST_TRIES = 50;

	private volatile List<String> names = new ArrayList<>();

	void load()
	{
		List<String> loaded = new ArrayList<>();
		try (InputStream in = CreatureNames.class.getResourceAsStream(FILE);
			BufferedReader reader = new BufferedReader(
				new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)))
		{
			for (String line = reader.readLine(); line != null; line = reader.readLine())
			{
				String name = line.trim();
				if (!name.isEmpty() && !name.startsWith(STRUCK_OUT))
				{
					loaded.add(name);
				}
			}
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Could not read the names for creatures", e);
		}
		names = loaded;
	}

	/** @return a random name, not one of those taken if that can be helped */
	String pick(Random random, Set<String> taken)
	{
		List<String> from = names;
		if (from.isEmpty())
		{
			return FALLBACK;
		}
		String name = from.get(random.nextInt(from.size()));
		for (int tries = 0; taken.contains(name) && tries < MOST_TRIES; tries++)
		{
			name = from.get(random.nextInt(from.size()));
		}
		return name;
	}
}
