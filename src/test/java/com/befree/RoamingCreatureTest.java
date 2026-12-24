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

import java.lang.reflect.Proxy;
import java.util.Deque;
import net.runelite.api.GameObject;
import java.util.Random;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class RoamingCreatureTest
{
	/** Open ground outside Lumbridge castle. */
	private static final WorldPoint START = new WorldPoint(3222, 3218, 0);
	private static final int CYCLES_PER_TICK = 30;

	private static WorldMeshAndRoamingTest.WorldHarness world;

	@BeforeClass
	public static void loadWorld() throws Exception
	{
		world = WorldMeshAndRoamingTest.WorldHarness.create();
	}

	private static RoamingCreature inView(Temperament temperament)
	{
		world.context.setTick(0);
		RoamingCreature creature = new RoamingCreature(42L, Species.SWAMP_LIZARD, temperament, START, 0, new LifeStory());
		creature.setTier(CreatureTier.SCENE, world.context, world.planner);
		return creature;
	}

	private static void live(RoamingCreature creature, WorldPoint player, int tick)
	{
		world.context.setTick(tick);
		creature.react(player, world.context);
		creature.advanceLocal(CYCLES_PER_TICK, world.context);
	}

	@Test
	public void wandersOffScreen()
	{
		RoamingCreature creature = new RoamingCreature(42L, Species.SWAMP_LIZARD, Temperament.INDIFFERENT, START, 0,
			new LifeStory());
		for (int tick = 0; tick < 400; tick += 5)
		{
			world.context.setTick(tick);
			creature.advanceFar(world.context, world.planner);
		}
		WorldPoint end = creature.currentTile();
		assertNotEquals(START, end);
		assertTrue("Spent most of its time walking", creature.getStory().getTilesWalked() > 100);
		assertTrue("No more than a tile a tick", creature.getStory().getTilesWalked() <= 400);
		assertFalse(world.mesh.isWater(end.getX(), end.getY(), end.getPlane()));
	}

	@Test
	public void scaredRunsFromThePlayerAtDoublePace()
	{
		RoamingCreature creature = inView(Temperament.SCARED);
		WorldPoint player = new WorldPoint(3224, 3218, 0);
		live(creature, player, 1);
		assertTrue(creature.isFleeing());
		live(creature, player, 2);
		assertEquals("Two tiles a tick", 4, creature.currentTile().distanceTo2D(START));
		for (int tick = 3; tick < 8; tick++)
		{
			live(creature, player, tick);
		}
		assertTrue(creature.currentTile().distanceTo2D(player) > RoamingCreature.SCARE_TILES);
	}

	@Test
	public void scaredRunsWhenReleasedAtThePlayersFeet()
	{
		RoamingCreature creature = inView(Temperament.SCARED);
		for (int tick = 1; tick < 8; tick++)
		{
			live(creature, START, tick);
		}
		assertTrue(creature.currentTile().distanceTo2D(START) > RoamingCreature.SCARE_TILES);
	}

	@Test
	public void scaredIgnoresAPlayerFarOffOrOnAnotherFloor()
	{
		RoamingCreature creature = inView(Temperament.SCARED);
		live(creature, new WorldPoint(3222 + RoamingCreature.SCARE_TILES + 1, 3218, 0), 1);
		assertFalse(creature.isFleeing());
		live(creature, new WorldPoint(3223, 3218, 1), 2);
		assertFalse(creature.isFleeing());
	}

	@Test
	public void fleeingNeverPassesBesideThePlayer()
	{
		Deque<int[]> escape = world.pathfinder.fleePath(3222, 3218, 0, 3224, 3218);
		assertFalse(escape.isEmpty());
		for (int[] tile : escape)
		{
			assertTrue(WorldLayout.span(tile[0] - 3224, tile[1] - 3218) > 1);
		}
	}

	@Test
	public void friendlyComesOverAndLaterLeaves()
	{
		RoamingCreature creature = inView(Temperament.FRIENDLY);
		WorldPoint player = new WorldPoint(3222, 3224, 0);
		boolean cameOver = false;
		boolean left = false;
		for (int tick = 1; tick < 600; tick++)
		{
			live(creature, player, tick);
			assertFalse(creature.isFleeing());
			int distance = creature.currentTile().distanceTo2D(player);
			cameOver |= distance <= 2;
			left |= cameOver && distance > RoamingCreature.NOTICE_TILES;
		}
		assertTrue("Came over", cameOver);
		assertTrue("Did not stay for ever", left);
	}

	@Test
	public void goesToLookAtATrapThenBolts()
	{
		for (Temperament temperament : Temperament.values())
		{
			WorldPoint trap = new WorldPoint(3222, 3224, 0);
			setTrap(trap);
			RoamingCreature creature = inView(temperament);
			int noises = 0;
			int nearest = Integer.MAX_VALUE;
			int tick = 1;
			for (; tick < 200 && noises == 0; tick++)
			{
				world.context.setTick(tick);
				noises += creature.react(null, world.context) ? 1 : 0;
				creature.advanceLocal(CYCLES_PER_TICK, world.context);
				nearest = Math.min(nearest, creature.currentTile().distanceTo2D(trap));
			}
			assertEquals(1, noises);
			assertEquals("Went up to it", 2, nearest);
			assertTrue(creature.isFleeing());
			assertTrue(creature.isMakingNoise(tick));
			assertEquals(1, creature.getStory().getTrapsDodged());

			for (int later = tick; later < tick + 6; later++)
			{
				live(creature, null, later);
			}
			assertTrue("Ran off", creature.currentTile().distanceTo2D(trap) > 6);
		}
	}

	@Test
	public void losesInterestInATrapThatIsGone()
	{
		WorldPoint trap = new WorldPoint(3222, 3224, 0);
		setTrap(trap);
		RoamingCreature creature = inView(Temperament.INDIFFERENT);
		for (int tick = 1; tick < 300; tick++)
		{
			world.context.setTick(tick);
			assertFalse(creature.react(null, world.context));
			creature.advanceLocal(CYCLES_PER_TICK, world.context);
			if (creature.currentTile().distanceTo2D(trap) <= 3)
			{
				world.context.getTraps().clear();
			}
		}
		assertEquals(0, creature.getStory().getTrapsDodged());
	}

	@Test
	public void everyButterflyKeepsAwayFromANet()
	{
		for (Temperament temperament : Temperament.values())
		{
			world.context.setTick(0);
			RoamingCreature butterfly = new RoamingCreature(42L, Species.RUBY_HARVEST, temperament, START, 0,
				new LifeStory());
			butterfly.setTier(CreatureTier.SCENE, world.context, world.planner);
			WorldPoint player = new WorldPoint(3224, 3218, 0);

			world.context.setNetOut(true);
			assertTrue(butterfly.react(player, world.context));
			assertTrue(butterfly.isFleeing());
			assertEquals(1, butterfly.getStory().getTrapsDodged());
			for (int tick = 1; tick < 8; tick++)
			{
				live(butterfly, player, tick);
			}
			assertTrue(butterfly.currentTile().distanceTo2D(player) > RoamingCreature.SCARE_TILES);
			assertEquals("Only says so once in a while", 1, butterfly.getStory().getTrapsDodged());
		}
	}

	@Test
	public void aButterflyJustLetGoIsOnlyScaredWhenApproachedAgain()
	{
		world.context.setNetOut(true);
		WorldPoint field = new WorldPoint(1265, 3718, 0);
		int leftAlone = 0;
		for (int seed = 0; seed < 40; seed++)
		{
			Temperament temperament = Temperament.values()[seed % Temperament.values().length];
			world.context.setTick(0);
			RoamingCreature butterfly = new RoamingCreature(seed * 31L + 1, Species.SUNLIGHT_MOTH, temperament, field, 0,
				new LifeStory());
			butterfly.setTier(CreatureTier.SCENE, world.context, world.planner);
			butterfly.letGoGently();
			int tick = 1;
			for (; tick < 100 && butterfly.currentTile().distanceTo2D(field) <= 7; tick++)
			{
				world.context.setSearchBudget(8);
				live(butterfly, field, tick);
				assertFalse("Took fright " + butterfly.currentTile().distanceTo2D(field) + " tiles away",
					butterfly.isFleeing());
			}
			assertTrue("Wanders away: " + butterfly.currentTile(), tick < 100);

			boolean bolted = false;
			for (int until = tick + 50; tick < until; tick++)
			{
				world.context.setSearchBudget(8);
				live(butterfly, field, tick);
				bolted |= butterfly.isFleeing();
			}
			leftAlone += bolted ? 0 : 1;
			if (!bolted)
			{
				for (int until = tick + 10; tick < until && !butterfly.isFleeing(); tick++)
				{
					WorldPoint at = butterfly.currentTile();
					world.context.setSearchBudget(8);
					live(butterfly, new WorldPoint(at.getX() + 4, at.getY(), at.getPlane()), tick);
				}
				assertTrue("Approached again, from seed " + seed + " at " + butterfly.currentTile(), butterfly.isFleeing());
			}
		}
		assertTrue("Seldom comes back by itself, even if friendly: " + leftAlone, leftAlone >= 38);
	}

	@Test
	public void netsAndTrapsOnlyBotherThoseCaughtInThem()
	{
		setTrap(new WorldPoint(3222, 3220, 0));
		RoamingCreature toy = new RoamingCreature(42L, Species.TOY_MOUSE, Temperament.INDIFFERENT, START, 0,
			new LifeStory());
		toy.setTier(CreatureTier.SCENE, world.context, world.planner);
		world.context.setNetOut(true);
		for (int tick = 1; tick < 200; tick++)
		{
			live(toy, START, tick);
			assertFalse(toy.isFleeing());
		}
		assertEquals(0, toy.getStory().getTrapsDodged());
	}

	@Test
	public void letveksRoamVampyriumWithNobodyThere()
	{
		WorldPoint tree = new WorldPoint(WorldMesh.VAMPYRIUM_X, WorldMesh.VAMPYRIUM_Y, 0);
		assertTrue(world.planner.isSafe(tree.getX(), tree.getY(), 0));
		RoamingCreature letvek = new RoamingCreature(7L, Species.LETVEK, Temperament.INDIFFERENT, tree, 0,
			new LifeStory());
		world.context.setTick(0);
		letvek.setTier(CreatureTier.FAR, world.context, world.planner);
		for (int tick = 1; tick < 5000; tick++)
		{
			world.context.setTick(tick);
			letvek.advanceFar(world.context, world.planner);
			WorldPoint at = letvek.currentTile();
			assertFalse("Stuck at " + at, letvek.isStuck(tick));
			assertTrue("Still in Vampyrium: " + at, at.getY() > 7600 && at.getY() < 8000);
		}
		assertTrue(letvek.getStory().getTilesWalked() > 100);

		WorldPoint moved = world.planner.pickScatterTile(new WorldPoint(2641, 7876, 0), null, new Random(1));
		assertTrue("Never carried off to the mainland", WorldMesh.isVampyrium(moved.getX(), moved.getY()));
	}

	@Test
	public void aCrowdDoesNotLeaveItStranded()
	{
		TileMap crowd = new TileMap(4096);
		for (int x = -30; x <= 30; x++)
		{
			for (int y = -30; y <= 30; y++)
			{
				crowd.addTo(RoamContext.tileKey(START.getX() + x, START.getY() + y, 0), 1L);
			}
		}
		world.context.setOccupancy(crowd);
		try
		{
			RoamingCreature creature = inView(Temperament.INDIFFERENT);
			for (int tick = 1; tick < 100; tick++)
			{
				world.context.setSearchBudget(8);
				live(creature, null, tick);
				assertFalse("Counted as stuck, and would be carried off", creature.isStuck(tick));
			}
			assertTrue(creature.getStory().getTilesWalked() > 0);
		}
		finally
		{
			world.context.setOccupancy(null);
		}
	}

	private static void setTrap(WorldPoint at)
	{
		GameObject object = (GameObject) Proxy.newProxyInstance(GameObject.class.getClassLoader(),
			new Class<?>[]{GameObject.class}, (proxy, method, args) ->
				method.getName().equals("getId") ? ObjectID.HUNTING_SAPLING_NET_SET_SWAMP
					: method.getName().equals("getWorldLocation") ? at : null);
		TrapWatcher traps = new TrapWatcher();
		traps.spawned(object);
		world.context.setTraps(traps);
	}

	@After
	public void takeTrapsAway()
	{
		world.context.setTraps(null);
		world.context.setNetOut(false);
		world.context.setSearchBudget(Integer.MAX_VALUE);
	}

	@Test
	public void indifferentTakesNoNotice()
	{
		RoamingCreature noticed = inView(Temperament.INDIFFERENT);
		RoamingCreature alone = inView(Temperament.INDIFFERENT);
		for (int tick = 1; tick < 100; tick++)
		{
			live(noticed, START, tick);
			alone.advanceLocal(CYCLES_PER_TICK, world.context);
		}
		assertEquals(alone.currentTile(), noticed.currentTile());
	}
}
