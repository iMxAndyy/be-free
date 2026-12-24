/*
 * Copyright (c) 2026, iMxAndyy
 * Copyright (c) 2026, Varzeki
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
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import net.runelite.api.JagexColor;
import net.runelite.api.Model;

/**
 * Draws a picture of a creature from its model: from the front, a little to one side and above, with
 * the faces filled furthest first. After GolemPortrait in Golems Don't Die.
 */
final class CreaturePortrait
{
	private static final double TURN = Math.toRadians(40);
	private static final int MARGIN = 6;
	private static final int OVERSIZE = 2;

	/** Third colours that are not colours: the face is one flat shade, or is not drawn at all. */
	private static final int FLAT = -1;
	private static final int HIDDEN = -2;
	private static final int CLEAR = 254;

	/** What the game's own palette is made with. */
	private static final double GAMMA = 0.8;
	private static final double HUE_OFFSET = 0.0078125;
	private static final double SATURATION_OFFSET = 0.0625;

	private CreaturePortrait()
	{
	}

	/** @return the picture, on a clear background, or null if the model has nothing to draw */
	static BufferedImage draw(Model model, Kind kind, int width, int height)
	{
		int count = model.getVerticesCount();
		if (count == 0)
		{
			return null;
		}
		float[] x = new float[count];
		float[] y = new float[count];
		float[] depth = new float[count];
		project(model, Math.toRadians(kind.getPicturePitch()), x, y, depth);

		float left = Float.MAX_VALUE;
		float right = -Float.MAX_VALUE;
		float top = Float.MAX_VALUE;
		float bottom = -Float.MAX_VALUE;
		float[] modelY = model.getVerticesY();
		for (int v = 0; v < count; v++)
		{
			if (modelY[v] > kind.getPictureFloor())
			{
				continue;
			}
			left = Math.min(left, x[v]);
			right = Math.max(right, x[v]);
			top = Math.min(top, y[v]);
			bottom = Math.max(bottom, y[v]);
		}
		float scale = Math.min((width - 2 * MARGIN) / Math.max(1f, right - left),
			(height - 2 * MARGIN) / Math.max(1f, bottom - top));
		for (int v = 0; v < count; v++)
		{
			x[v] = (width / 2f + (x[v] - (left + right) / 2) * scale) * OVERSIZE;
			y[v] = (height / 2f + (y[v] - (top + bottom) / 2) * scale) * OVERSIZE;
		}

		// Drawn large and shrunk: smoothing each face on its own would leave gaps between them.
		BufferedImage large = new BufferedImage(width * OVERSIZE, height * OVERSIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = large.createGraphics();
		drawFaces(graphics, model, kind.getPictureFloor(), x, y, depth);
		graphics.dispose();

		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		graphics.drawImage(large, 0, 0, width, height, null);
		graphics.dispose();
		return image;
	}

	/** Turns and tilts the model. In a model y runs downwards, as it does in a picture. */
	private static void project(Model model, double pitch, float[] x, float[] y, float[] depth)
	{
		float[] modelX = model.getVerticesX();
		float[] modelY = model.getVerticesY();
		float[] modelZ = model.getVerticesZ();
		float turnSin = (float) Math.sin(TURN);
		float turnCos = (float) Math.cos(TURN);
		float pitchSin = (float) Math.sin(pitch);
		float pitchCos = (float) Math.cos(pitch);
		for (int v = 0; v < x.length; v++)
		{
			float away = modelX[v] * turnSin + modelZ[v] * turnCos;
			x[v] = modelX[v] * turnCos - modelZ[v] * turnSin;
			y[v] = modelY[v] * pitchCos - away * pitchSin;
			depth[v] = away * pitchCos + modelY[v] * pitchSin;
		}
	}

	private static void drawFaces(Graphics2D graphics, Model model, int floor, float[] x, float[] y, float[] depth)
	{
		int[] first = model.getFaceIndices1();
		int[] second = model.getFaceIndices2();
		int[] third = model.getFaceIndices3();
		float[] modelY = model.getVerticesY();
		int[] colour1 = model.getFaceColors1();
		int[] colour2 = model.getFaceColors2();
		int[] colour3 = model.getFaceColors3();
		byte[] transparency = model.getFaceTransparencies();

		int faces = model.getFaceCount();
		Integer[] order = new Integer[faces];
		Arrays.setAll(order, face -> face);
		Arrays.sort(order, (one, other) -> Float.compare(
			depth[first[other]] + depth[second[other]] + depth[third[other]],
			depth[first[one]] + depth[second[one]] + depth[third[one]]));

		for (int face : order)
		{
			if (colour3[face] == HIDDEN || transparency != null && (transparency[face] & 0xFF) >= CLEAR)
			{
				continue;
			}
			int a = first[face];
			int b = second[face];
			int c = third[face];
			if (Math.max(modelY[a], Math.max(modelY[b], modelY[c])) > floor)
			{
				continue;
			}
			graphics.setColor(colour3[face] == FLAT ? colour(colour1[face])
				: mean(colour(colour1[face]), colour(colour2[face]), colour(colour3[face])));
			graphics.fillPolygon(
				new int[]{Math.round(x[a]), Math.round(x[b]), Math.round(x[c])},
				new int[]{Math.round(y[a]), Math.round(y[b]), Math.round(y[c])}, 3);
		}
	}

	private static Color mean(Color one, Color two, Color three)
	{
		return new Color(
			(one.getRed() + two.getRed() + three.getRed()) / 3,
			(one.getGreen() + two.getGreen() + three.getGreen()) / 3,
			(one.getBlue() + two.getBlue() + three.getBlue()) / 3);
	}

	/** A colour packed the game's way, as its palette would show it. */
	private static Color colour(int packed)
	{
		short hsl = (short) packed;
		double hue = JagexColor.unpackHue(hsl) / 64.0 + HUE_OFFSET;
		double saturation = JagexColor.unpackSaturation(hsl) / 8.0 + SATURATION_OFFSET;
		double lightness = JagexColor.unpackLuminance(hsl) / 128.0;
		double most = lightness < 0.5 ? lightness * (1 + saturation) : lightness + saturation - lightness * saturation;
		double least = 2 * lightness - most;
		return new Color(channel(least, most, hue + 1 / 3.0), channel(least, most, hue), channel(least, most, hue - 1 / 3.0));
	}

	private static int channel(double least, double most, double hue)
	{
		double at = hue - Math.floor(hue);
		double level = at < 1 / 6.0 ? least + (most - least) * 6 * at
			: at < 0.5 ? most
			: at < 2 / 3.0 ? least + (most - least) * (2 / 3.0 - at) * 6
			: least;
		return Math.min(255, (int) (Math.pow(level, GAMMA) * 256));
	}
}
