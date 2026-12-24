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
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

/** Marks free creatures in the world, and shows the noise one makes at a trap. */
@Singleton
class CreatureOverlay extends Overlay
{
	private static final String LABEL = "Free";
	private static final String NOISE = "Hsss!";
	private static final Color SELECTED = Color.WHITE;
	private static final int OUTLINE_WIDTH = 2;
	private static final int OUTLINE_FEATHER = 2;
	private static final int TEXT_GAP = 20;

	private final Client client;
	private final BeFreePlugin plugin;
	private final BeFreeConfig config;
	private final ModelOutlineRenderer outlines;

	@Inject
	CreatureOverlay(Client client, BeFreePlugin plugin, BeFreeConfig config, ModelOutlineRenderer outlines)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.outlines = outlines;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		MarkerStyle style = config.marker();
		Color colour = config.markerColour();
		int tick = client.getTickCount();
		for (RoamingCreature creature : plugin.getCreatures())
		{
			FakeCreature renderer = creature.getRenderer();
			if (renderer == null)
			{
				continue;
			}
			boolean selected = creature == plugin.getSelected();
			if (selected || style.isOutlined())
			{
				outlines.drawOutline(renderer, OUTLINE_WIDTH, selected ? SELECTED : colour, OUTLINE_FEATHER);
			}
			if (creature.isMakingNoise(tick))
			{
				drawAbove(graphics, renderer, NOISE, Color.YELLOW);
			}
			else if (style.isLabelled())
			{
				drawAbove(graphics, renderer, LABEL, colour);
			}
		}
		return null;
	}

	private void drawAbove(Graphics2D graphics, FakeCreature renderer, String text, Color colour)
	{
		graphics.setFont(FontManager.getRunescapeBoldFont());
		Point at = Perspective.getCanvasTextLocation(client, graphics, renderer.getLocation(), text,
			renderer.getBaseModel().getModelHeight() + TEXT_GAP);
		if (at != null)
		{
			OverlayUtil.renderTextLocation(graphics, at, text, colour);
		}
	}
}
