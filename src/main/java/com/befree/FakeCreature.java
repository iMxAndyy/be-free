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

import java.awt.Shape;
import net.runelite.api.AnimationController;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.Perspective;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;

/**
 * Client-side renderer for a {@link RoamingCreature} while it is inside the loaded
 * scene. Position and movement live on {@link RoamingCreature}; this class only syncs
 * transforms and animates the model.
 */
class FakeCreature extends RuneLiteObject
{
	private final Client client;
	private final RoamingCreature creature;
	private final CreatureModelFactory modelFactory;
	private final AnimationController animation;

	private int loadedAnimationId = Integer.MIN_VALUE;

	FakeCreature(Client client, RoamingCreature creature, Model baseModel, CreatureModelFactory modelFactory)
	{
		super(client);
		this.client = client;
		this.creature = creature;
		setModel(baseModel);
		this.modelFactory = modelFactory;
		this.animation = new AnimationController(client, -1);
		this.animation.setOnFinished(AnimationController::loop);

		syncTransform();
		applyPose();
	}

	@Override
	public void tick(int ticksSinceLastFrame)
	{
		syncTransform();
		applyPose();
		// The legs keep up with the ground when it runs.
		animation.tick(creature.isFleeing() ? ticksSinceLastFrame * 2 : ticksSinceLastFrame);
	}

	@Override
	public Model getModel()
	{
		if (animation.getAnimation() == null)
		{
			return getBaseModel();
		}
		Model posed = animation.animate(getBaseModel());
		return posed == null ? getBaseModel() : posed;
	}

	boolean isUnder(int mouseX, int mouseY)
	{
		Shape shape = Perspective.getClickbox(client, client.getTopLevelWorldView(), getModel(), getOrientation(),
			getX(), getY(), getZ());
		return shape != null && shape.contains(mouseX, mouseY);
	}

	private void syncTransform()
	{
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null)
		{
			return;
		}
		int localX = creature.getFineX() - wv.getBaseX() * RoamingCreature.TILE;
		int localY = creature.getFineY() - wv.getBaseY() * RoamingCreature.TILE;

		setX(localX);
		setY(localY);
		setWorldView(wv.getId());
		setLevel(creature.getPlane());
		setOrientation(creature.getOrientation());

		if (RoamingCreature.isInScene(wv, localX, localY))
		{
			// Heights grow downwards, so a hop's lift is taken off the ground height.
			setZ(Perspective.getTileHeight(client, new LocalPoint(localX, localY, wv), creature.getPlane()) - creature.jumpArc());
		}
	}

	private void applyPose()
	{
		int wanted = creature.currentPoseAnimation();
		if (wanted != loadedAnimationId || animation.getAnimation() == null)
		{
			loadedAnimationId = wanted;
			animation.setAnimation(modelFactory.animationFor(wanted));
		}
	}
}
