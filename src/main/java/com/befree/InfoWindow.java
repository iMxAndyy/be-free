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

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/**
 * The window about the creature the player asked about: its picture and its life so far. It can be
 * dragged by any part of it, and closed with the cross in its corner.
 */
@Singleton
class InfoWindow extends OverlayPanel
{
	private static final int WIDTH = 230;
	static final int PICTURE_WIDTH = WIDTH - 2 * ComponentConstants.STANDARD_BORDER;
	static final int PICTURE_HEIGHT = 130;

	private static final Point FIRST_PLACE = new Point(20, 60);
	private static final Color BACKGROUND = new Color(62, 53, 41, 235);
	private static final Color TITLE = new Color(0xFF, 0x98, 0x1F);

	/** The square in the top right corner that closes it, and the cross inside that. */
	private static final int CLOSE_SIZE = 20;
	private static final int CROSS_INSET = 6;

	private final Client client;
	private final ClientThread clientThread;
	private final ConfigManager configManager;
	private final BeFreePlugin plugin;

	private String title;
	private BufferedImage picture;
	private Map<String, String> facts = Collections.emptyMap();

	@Inject
	InfoWindow(Client client, ClientThread clientThread, ConfigManager configManager, BeFreePlugin plugin)
	{
		super(plugin);
		this.client = client;
		this.clientThread = clientThread;
		this.configManager = configManager;
		this.plugin = plugin;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		// It has its own way of being moved, without holding Alt, and remembers where it was itself.
		setMovable(false);
		setResizable(false);
		panelComponent.setBackgroundColor(BACKGROUND);
	}

	/** The name it is known to RuneLite by, among the overlays of every other plugin. */
	@Override
	public String getName()
	{
		return "BeFreeInfoWindow";
	}

	/** Puts it back where the player last left it. */
	void restorePlace()
	{
		Point place = configManager.getConfiguration(BeFreeConfig.GROUP, BeFreeConfig.WINDOW_PLACE_KEY, Point.class);
		setPreferredLocation(place == null ? FIRST_PLACE : place);
	}

	void show(String title, Map<String, String> facts)
	{
		this.title = title;
		this.facts = facts;
	}

	void setPicture(BufferedImage picture)
	{
		this.picture = picture;
	}

	void hide()
	{
		title = null;
		picture = null;
		facts = Collections.emptyMap();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (title == null)
		{
			return null;
		}
		panelComponent.setPreferredSize(new Dimension(WIDTH, 0));
		panelComponent.getChildren().add(TitleComponent.builder().text(title).color(TITLE).build());
		if (picture != null)
		{
			panelComponent.getChildren().add(new ImageComponent(picture));
		}
		for (Map.Entry<String, String> fact : facts.entrySet())
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left(fact.getKey())
				.right(fact.getValue())
				.build());
		}
		Dimension size = super.render(graphics);
		drawCross(graphics);
		return size;
	}

	private static void drawCross(Graphics2D graphics)
	{
		int left = WIDTH - CLOSE_SIZE + CROSS_INSET;
		int right = WIDTH - CROSS_INSET;
		int bottom = CLOSE_SIZE - CROSS_INSET;
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setStroke(new BasicStroke(2));
		graphics.setColor(TITLE);
		graphics.drawLine(left, CROSS_INSET, right, bottom);
		graphics.drawLine(left, bottom, right, CROSS_INSET);
	}

	/** Whether a click there would land on the window, and not on the game behind it. */
	boolean covers(int x, int y)
	{
		return getBounds().contains(x, y);
	}

	/**
	 * Clicks on the window are the window's, and never reach the game behind it. These come in on
	 * the interface's own thread, not the client's.
	 */
	private final MouseAdapter mouse = new MouseAdapter()
	{
		/** Where on the window it was taken hold of, or null when it is not being dragged. */
		private Point grip;
		private boolean pressed;

		@Override
		public MouseEvent mousePressed(MouseEvent event)
		{
			// A right-click menu can lie over the window, and is then what is being clicked.
			pressed = covers(event.getX(), event.getY()) && !client.isMenuOpen();
			grip = null;
			if (!pressed)
			{
				return event;
			}
			event.consume();
			if (event.getButton() == MouseEvent.BUTTON1)
			{
				Rectangle bounds = getBounds();
				Point at = new Point(event.getX() - bounds.x, event.getY() - bounds.y);
				if (at.x >= WIDTH - CLOSE_SIZE && at.y < CLOSE_SIZE)
				{
					clientThread.invokeLater(() -> plugin.select(null));
				}
				else
				{
					grip = at;
				}
			}
			return event;
		}

		@Override
		public MouseEvent mouseDragged(MouseEvent event)
		{
			if (grip != null)
			{
				setPreferredLocation(new Point(event.getX() - grip.x, event.getY() - grip.y));
			}
			if (pressed)
			{
				event.consume();
			}
			return event;
		}

		@Override
		public MouseEvent mouseReleased(MouseEvent event)
		{
			if (grip != null)
			{
				grip = null;
				// Where it was drawn, which is always on the screen, wherever the mouse went.
				Point place = getBounds().getLocation();
				setPreferredLocation(place);
				configManager.setConfiguration(BeFreeConfig.GROUP, BeFreeConfig.WINDOW_PLACE_KEY, place);
			}
			if (pressed)
			{
				event.consume();
			}
			return event;
		}

		@Override
		public MouseEvent mouseClicked(MouseEvent event)
		{
			if (pressed)
			{
				event.consume();
			}
			return event;
		}
	};

	MouseAdapter getMouse()
	{
		return mouse;
	}
}
