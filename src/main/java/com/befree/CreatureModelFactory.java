/*
 * Copyright (c) 2026, iMxAndyy
 * Copyright (c) 2026, maiko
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

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Animation;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;

/**
 * Builds and caches unposed rest-pose {@link Model}s and {@link Animation}s for
 * roaming creatures directly from the game cache.
 */
@Slf4j
@Singleton
class CreatureModelFactory
{
	private static final int BASE_AMBIENT = 64;
	private static final int BASE_CONTRAST = 850;
	private static final int LIGHT_X = -30;
	private static final int LIGHT_Y = -50;
	private static final int LIGHT_Z = -30;
	private static final int UNSCALED = 128;

	@Inject
	private Client client;

	@Inject
	private BeFreeConfig config;

	private final Map<Species, Model> models = new EnumMap<>(Species.class);
	private final Map<Integer, Animation> animations = new HashMap<>();

	Model modelFor(Species species)
	{
		Model model = models.get(species);
		if (model == null)
		{
			model = build(species);
			if (model != null)
			{
				models.put(species, model);
			}
		}
		return model;
	}

	Animation animationFor(int animationId)
	{
		if (animationId < 0)
		{
			return null;
		}
		if (animations.containsKey(animationId))
		{
			return animations.get(animationId);
		}
		Animation loaded = client.loadAnimation(animationId);
		animations.put(animationId, loaded);
		return loaded;
	}

	void clear()
	{
		models.clear();
		animations.clear();
	}

	private Model build(Species species)
	{
		try
		{
			NPCComposition npc = client.getNpcDefinition(species.getNpcId());
			int[] ids = npc == null ? null : npc.getModels();
			if (ids == null || ids.length == 0)
			{
				return null;
			}
			ModelData[] parts = new ModelData[ids.length];
			for (int i = 0; i < ids.length; i++)
			{
				ModelData part = client.loadModelData(ids[i]);
				if (part == null)
				{
					log.debug("Model part {} not yet loaded for {}", ids[i], species);
					return null;
				}
				parts[i] = part;
			}

			ModelData merged = parts.length == 1 ? parts[0] : client.mergeModels(parts, parts.length);
			if (merged == null)
			{
				return null;
			}

			merged = merged.cloneColors().cloneVertices();

			short[] from = npc.getColorToReplace();
			short[] to = npc.getColorToReplaceWith();
			if (from != null && to != null)
			{
				for (int i = 0; i < Math.min(from.length, to.length); i++)
				{
					merged.recolor(from[i], to[i]);
				}
			}

			if (config.ownColours())
			{
				short[] colours = merged.getFaceColors();
				for (int i = 0; i < colours.length; i++)
				{
					colours[i] = species.freeColour(colours[i]);
				}
			}

			int width = scale(npc.getWidthScale(), species);
			int height = scale(npc.getHeightScale(), species);
			if (width != UNSCALED || height != UNSCALED)
			{
				merged.scale(width, height, width);
			}

			Model model = merged.light(BASE_AMBIENT, BASE_CONTRAST, LIGHT_X, LIGHT_Y, LIGHT_Z);
			if (model != null)
			{
				model.calculateBoundsCylinder();
			}
			return model;
		}
		catch (RuntimeException e)
		{
			log.debug("Could not build a model for {}", species, e);
			return null;
		}
	}

	private static int scale(int npcScale, Species species)
	{
		return (npcScale <= 0 ? UNSCALED : npcScale) * species.getSizePercent() / 100;
	}
}
