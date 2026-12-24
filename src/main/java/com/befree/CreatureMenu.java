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

import java.awt.Polygon;
import java.util.Locale;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Perspective;
import net.runelite.api.Point;

/** Adds an Info option to the menu for each free creature under the mouse. */
@Singleton
class CreatureMenu
{
	private static final String TARGET_COLOUR = "<col=ffff00>";

	/** How many tiles across to look around a creature before the slower, exact check. */
	private static final int ROUGH_TILES = 3;

	/** Just above Cancel, and the very top, which is also what a left click does. */
	private static final int BOTTOM = 1;
	private static final int TOP = -1;

	private final Client client;

	@Inject
	CreatureMenu(Client client)
	{
		this.client = client;
	}

	void addEntries(Iterable<RoamingCreature> creatures, RoamingCreature selected, boolean leftClick,
		Consumer<RoamingCreature> onInfo)
	{
		Point mouse = client.getMouseCanvasPosition();
		Menu menu = client.getMenu();
		boolean overWorld = false;
		boolean nothingElse = true;
		for (MenuEntry entry : menu.getMenuEntries())
		{
			// "Walk here" is only offered with the mouse over the world and not over an interface.
			overWorld |= entry.getType() == MenuAction.WALK;
			nothingElse &= entry.getType() == MenuAction.WALK || entry.getType() == MenuAction.CANCEL;
		}
		if (!overWorld)
		{
			return;
		}

		for (RoamingCreature creature : creatures)
		{
			FakeCreature renderer = creature.getRenderer();
			if (renderer == null || !isUnder(renderer, mouse))
			{
				continue;
			}
			// Never in the way of anything the game offers here, such as a trap or a real lizard.
			menu.createMenuEntry(leftClick && nothingElse ? TOP : BOTTOM)
				.setOption(creature == selected ? "Close info" : "Info")
				.setTarget(TARGET_COLOUR + "Free " + creature.getSpecies().getName().toLowerCase(Locale.ENGLISH) + "</col>")
				.setType(MenuAction.RUNELITE)
				.onClick(e -> onInfo.accept(creature));
		}
	}

	private boolean isUnder(FakeCreature renderer, Point mouse)
	{
		Polygon around = Perspective.getCanvasTileAreaPoly(client, renderer.getLocation(), ROUGH_TILES);
		return around != null && around.getBounds().contains(mouse.getX(), mouse.getY())
			&& renderer.isUnder(mouse.getX(), mouse.getY());
	}
}
