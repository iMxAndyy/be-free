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
	SWAMP_LIZARD("Swamp lizard", Kind.LIZARD, ItemID.GREEN_SALAMANDER, NpcID.SALAMANDER_GREEN, 5, 0, 10),
	ORANGE_SALAMANDER("Orange salamander", Kind.LIZARD, ItemID.ORANGE_SALAMANDER, NpcID.SALAMANDER_ORANGE, 3, 0, 6),
	RED_SALAMANDER("Red salamander", Kind.LIZARD, ItemID.RED_SALAMANDER, NpcID.SALAMANDER_RED, -5, 0, 8),
	BLACK_SALAMANDER("Black salamander", Kind.LIZARD, ItemID.BLACK_SALAMANDER, NpcID.SALAMANDER_BLACK, -14, 2, 14),
	TECU_SALAMANDER("Tecu salamander", Kind.LIZARD, ItemID.MOUNTAIN_SALAMANDER, NpcID.SALAMANDER_MOUNTAIN, 5, 0, 0),
	IMMATURE_TECU_SALAMANDER("Immature tecu salamander", Kind.LIZARD, ItemID.IMMATURE_MOUNTAIN_SALAMANDER,
		NpcID.SALAMANDER_MOUNTAIN, 5, 0, 0),

	RUBY_HARVEST("Ruby harvest", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_RUBY, NpcID.BUTTERFLY_RUBY, -6, 0, 12),
	SAPPHIRE_GLACIALIS("Sapphire glacialis", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_GLACIALIS,
		NpcID.BUTTERFLY_GLACIALIS, 6, 0, 8),
	SNOWY_KNIGHT("Snowy knight", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_SNOWY, NpcID.BUTTERFLY_SNOWY, -8, 1, -8),
	BLACK_WARLOCK("Black warlock", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_WARLOCK, NpcID.BUTTERFLY_WARLOCK, -10, 2, 14),
	SUNLIGHT_MOTH("Sunlight moth", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_SUNMOTH, NpcID.MOTH_SUNLIGHT, -3, 0, 10),
	MOONLIGHT_MOTH("Moonlight moth", Kind.BUTTERFLY, ItemID.BUTTERFLY_JAR_MOONMOTH, NpcID.MOTH_MOONLIGHT, 6, 0, 8),

	LETVEK("Letvek", Kind.LETVEK, ItemID.LETVEK_IN_A_BUCKET, NpcID.HUNTING_LETVEK, 8, 1, 8),

	/** Toys never live wild, so there is nothing to tell them from and they keep their colours. */
	TOY_SOLDIER("Toy soldier", Kind.TOY, ItemID.POH_TOY_SOLDIER_WOUND, NpcID.POH_TOY_SOLDIER_1OP, 0, 0, 0),
	TOY_DOLL("Toy doll", Kind.TOY, ItemID.POH_TOY_DOLL_WOUND, NpcID.POH_TOY_DOLL_1OP, 0, 0, 0),
	TOY_MOUSE("Toy mouse", Kind.TOY, ItemID.POH_TOY_MOUSE_WOUND, NpcID.POH_TOY_MOUSE_1OP, 0, 0, 0);

	private static final int FULL_SIZE = 100;
	private static final int IMMATURE_SIZE = 70;

	private static final Species[] ALL = values();

	private final String name;
	private final Kind kind;
	private final int itemId;
	private final int npcId;

	/**
	 * How far a free one's colour is from the game's, in the game's own hue, saturation and lightness:
	 * enough to tell by, without being taken for another species.
	 */
	private final int hueShift;
	private final int saturationShift;
	private final int lightnessShift;

	/** There is no immature NPC, so it is the adult drawn smaller. */
	int getSizePercent()
	{
		return this == IMMATURE_TECU_SALAMANDER ? IMMATURE_SIZE : FULL_SIZE;
	}

	/** The game asks "are you sure?" first, so the item can leave long after the click. */
	boolean isConfirmedFirst()
	{
		return this == TECU_SALAMANDER || this == LETVEK;
	}

	/** Whether choosing this on the item sets it free. A letvek fed with sap scurries off just the same. */
	boolean isFreedBy(String option)
	{
		return option.startsWith("Release") || this == LETVEK && option.equals("Use");
	}

	int getWalkAnimation()
	{
		switch (this)
		{
			case LETVEK:
				return AnimationID.NPC_LETVEK_WALK01;
			case TOY_SOLDIER:
				return AnimationID.POH_TOY_SOLDIER_WALK;
			case TOY_DOLL:
				return AnimationID.POH_TOY_DOLL_WALK;
			case TOY_MOUSE:
				return AnimationID.POH_TOY_MOUSE_WALK;
			default:
				return kind == Kind.BUTTERFLY ? AnimationID.BUTTERFLY_HOVER : AnimationID.SALAMANDER_WALK;
		}
	}

	int getIdleAnimation()
	{
		switch (this)
		{
			case LETVEK:
				return AnimationID.NPC_LETVEK_IDLE01;
			case TOY_SOLDIER:
				return AnimationID.POH_TOY_SOLDIER_READY;
			case TOY_DOLL:
				return AnimationID.POH_TOY_DOLL_READY;
			case TOY_MOUSE:
				// It has no other, in the game either.
				return AnimationID.POH_TOY_MOUSE_WALK;
			default:
				return kind == Kind.BUTTERFLY ? AnimationID.BUTTERFLY_HOVER : AnimationID.SALAMANDER_READY;
		}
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
