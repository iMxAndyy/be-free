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

import lombok.AllArgsConstructor;
import lombok.Getter;
import net.runelite.api.JagexColor;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;

/**
 * The creatures that can be set free: the item that is released, and the NPC whose look it takes.
 *
 * <p>The names of these constants are written to players' saved data, so never rename one.
 */
@Getter
@AllArgsConstructor
enum Species
{
	SWAMP_LIZARD("Swamp lizard", ItemID.GREEN_SALAMANDER, NpcID.SALAMANDER_GREEN, 100, false,
		5, 0, 10),
	ORANGE_SALAMANDER("Orange salamander", ItemID.ORANGE_SALAMANDER, NpcID.SALAMANDER_ORANGE, 100, false,
		3, 0, 6),
	RED_SALAMANDER("Red salamander", ItemID.RED_SALAMANDER, NpcID.SALAMANDER_RED, 100, false,
		-5, 0, 8),
	BLACK_SALAMANDER("Black salamander", ItemID.BLACK_SALAMANDER, NpcID.SALAMANDER_BLACK, 100, false,
		-14, 2, 14),
	TECU_SALAMANDER("Tecu salamander", ItemID.MOUNTAIN_SALAMANDER, NpcID.SALAMANDER_MOUNTAIN, 100, true,
		5, 0, 0),
	/** There is no immature NPC, so it is the adult drawn smaller. */
	IMMATURE_TECU_SALAMANDER("Immature tecu salamander", ItemID.IMMATURE_MOUNTAIN_SALAMANDER, NpcID.SALAMANDER_MOUNTAIN, 70, false,
		5, 0, 0);

	private static final Species[] ALL = values();

	private final String name;
	private final int itemId;
	private final int npcId;
	private final int sizePercent;
	/** The game asks "are you sure?" first, so the item can leave long after the click. */
	private final boolean confirmedFirst;

	/**
	 * How far a free one's colour is from the game's, in the game's own hue, saturation and lightness:
	 * enough to tell by, without being taken for another species.
	 */
	private final int hueShift;
	private final int saturationShift;
	private final int lightnessShift;

	int getWalkAnimation()
	{
		return AnimationID.SALAMANDER_WALK;
	}

	int getIdleAnimation()
	{
		return AnimationID.SALAMANDER_READY;
	}

	/** @return the colour a free one has where the game's own has this one */
	short freeColour(short gameColour)
	{
		return JagexColor.packHSL(
			JagexColor.unpackHue(gameColour) + hueShift,
			clamp(JagexColor.unpackSaturation(gameColour) + saturationShift, JagexColor.SATURATION_MAX),
			clamp(JagexColor.unpackLuminance(gameColour) + lightnessShift, JagexColor.LUMINANCE_MAX));
	}

	private static int clamp(int value, int most)
	{
		return Math.max(0, Math.min(most, value));
	}

	static Species forItem(int itemId)
	{
		for (Species species : ALL)
		{
			if (species.itemId == itemId)
			{
				return species;
			}
		}
		return null;
	}

	/** The species saved under this name, or null if this version does not know it. */
	static Species forName(String name)
	{
		for (Species species : ALL)
		{
			if (species.name().equals(name))
			{
				return species;
			}
		}
		return null;
	}
}
