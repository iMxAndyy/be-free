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

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(BeFreeConfig.GROUP)
public interface BeFreeConfig extends Config
{
	String GROUP = "be-free";

	/** Where each game account's creatures are saved. Not a setting, so it has no item below. */
	String CREATURES_KEY = "creatures";

	/** Where the info window was last left. Not a setting either. */
	String WINDOW_PLACE_KEY = "infoWindowPlace";

	@Range(max = 200)
	@ConfigItem(
		keyName = "maximumCreatures",
		name = "Maximum lizards",
		description = "How many lizards can be free at once. At the limit, releasing another makes the oldest leave. "
			+ "0 stops any more being set free."
	)
	default int maximumLizards()
	{
		return 50;
	}

	@Range(max = 100)
	@ConfigItem(
		keyName = "maximumButterflies",
		name = "Maximum butterflies",
		description = "How many butterflies can be free at once. At the limit, releasing another makes the oldest leave. "
			+ "0 stops any more being set free."
	)
	default int maximumButterflies()
	{
		return 30;
	}

	@Range(max = 100)
	@ConfigItem(
		keyName = "maximumLetveks",
		name = "Maximum letveks",
		description = "How many letveks can be free at once. At the limit, releasing another makes the oldest leave. "
			+ "0 stops any more being set free."
	)
	default int maximumLetveks()
	{
		return 20;
	}

	@Range(max = 100)
	@ConfigItem(
		keyName = "maximumToys",
		name = "Maximum toys",
		description = "How many toys can be free at once. At the limit, releasing another makes the oldest leave. "
			+ "0 stops any more being set free."
	)
	default int maximumToys()
	{
		return 20;
	}

	@ConfigItem(
		keyName = "ownColours",
		name = "Different colours",
		description = "Free creatures are a slightly different colour from the game's own, which can be caught"
	)
	default boolean ownColours()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNames",
		name = "Show names",
		description = "Shows each free creature's name above its head"
	)
	default boolean showNames()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "nameColour",
		name = "Name colour",
		description = "The colour of the names"
	)
	default Color nameColour()
	{
		return new Color(0xFF, 0xE7, 0x00);
	}

	@ConfigItem(
		keyName = "leftClickInfo",
		name = "Left-click for info",
		description = "Left-clicking a free creature shows its info, where there is nothing else to click. "
			+ "Right-clicking always offers it."
	)
	default boolean leftClickInfo()
	{
		return true;
	}

	@ConfigItem(
		keyName = "trapNoises",
		name = "Trap noises",
		description = "Lizards squeak when they recognise a trap, at your area sound volume"
	)
	default boolean trapNoises()
	{
		return true;
	}
}
