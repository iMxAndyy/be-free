/*
 * Copyright (c) 2026, iMxAndyy
 * Copyright (c) 2026, maiko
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;

/**
 * Where one free creature is, what it is doing, and how it feels about the player.
 *
 * <p>Uses a three-tier simulation model ({@link CreatureTier#SCENE},
 * {@link CreatureTier#NEAR}, {@link CreatureTier#FAR}): nearby creatures walk tile-by-tile
 * over live collision and {@link WorldMesh}, traverse doors, ladders, stairs,
 * stiles, caves, and shortcuts using their own safe walk/idle animations, and
 * keep personal space from other creatures; distant creatures follow pure-function
 * {@link Itinerary} legs planned over the full world mesh and transport network.
 */
class RoamingCreature
{
	static final int TILE = 128;
	static final int PENNED_TILES = 80;

	private static final int CYCLES_PER_TILE = 30;
	private static final int TURN_PER_CYCLE = 24;
	private static final int DWELL_MIN = 25;
	private static final int DWELL_SPREAD = 135;

	private static final int MIN_COOLDOWN_TICKS = 25;
	private static final int PENNED_COOLDOWN_TICKS = 8;
	private static final int OPEN_DOOR_SPAN = 2;
	private static final int WAY_OUT_REACH = 10;

	/** How far from the tile just entered a transport is noticed, and the base chance of taking it. */
	private static final int TRANSPORT_REACH = 3;
	private static final float TRANSPORT_CHANCE = 0.3f;

	/** How far a creature in a crowded region looks for a transport to leave by. */
	private static final int TRANSPORT_SEEK_RADIUS = 12;
	private static final int SEEK_TRIES = 4;

	/** Path search costs against the per-frame budget; see {@link RoamContext#spendSearch}. */
	private static final int FIND_PATH_COST = 1;
	private static final int WANDER_COST = 3;

	/** How long after a same-plane hop the next one still belongs to the same crossing, in ticks. */
	private static final int CROSSING_TICKS = 20;

	/** Turning to face an obstacle before using it: furthest far side, how far off, longest turn. */
	private static final int FACE_REACH = 12;
	private static final int FACE_FIRST_OFF = 256;
	private static final int FACE_MOST_CYCLES = 50;

	/** Peak height of a hop across stepping stones or a gap, in local units. */
	private static final int JUMP_ARC_HEIGHT = 26;

	/** Calls of {@link #workFree} spent spinning on the spot before backing out. */
	private static final int EDDY_CYCLES = 3;

	/** How far one just let go gets before it takes notice of the player. */
	private static final int CLEAR_TILES = 7;

	/** How near the player comes before a scared creature runs. */
	static final int SCARE_TILES = 5;

	/** How near the player is before a friendly creature may come over, and how near it comes. */
	static final int NOTICE_TILES = 8;
	private static final int BESIDE_TILES = 2;
	private static final float GREET_CHANCE = 0.2f;
	private static final int GREET_TICKS = 15;
	private static final int GREET_REST_TICKS = 50;
	private static final int LOOK_TICKS = 2;

	/** How near a trap catches its eye, how close it goes, and how long it looks before it remembers. */
	static final int TRAP_NOTICE_TILES = 8;
	private static final int TRAP_INSPECT_TILES = 2;
	private static final int TRAP_INSPECT_TICKS = 3;
	private static final float TRAP_CHANCE = 0.1f;
	private static final int TRAP_REST_TICKS = 200;
	private static final int TRAP_RETRY_TICKS = 25;
	private static final int NOISE_TICKS = 3;

	/** Failed searches before it stops keeping its distance from others, and before it is stuck. */
	private static final int LONELY_SEARCHES = 2;
	private static final int STUCK_SEARCHES = 12;
	private static final int STUCK_TICKS = 500;
	private static final int PROGRESS_TILES = 3;

	@Getter
	private final long id;

	@Getter
	private final Species species;

	@Getter
	private final Temperament temperament;

	@Getter
	private final LifeStory story;

	/** Null for one saved before they had names, until it is given one. */
	@Getter
	@Setter
	private String name;

	private final Random random;
	private final TransportMemory transportMemory = new TransportMemory();

	@Getter
	private int fineX;

	@Getter
	private int fineY;

	@Getter
	private int plane;

	@Getter
	private int orientation;

	private int targetOrientation;

	@Getter
	private boolean walking;

	@Getter
	@Setter
	private FakeCreature renderer;

	@Getter
	private CreatureTier tier = CreatureTier.FAR;

	/** Tile-by-tile path and step interpolation for SCENE and NEAR tiers. */
	private final Deque<int[]> path = new ArrayDeque<>();
	private int stepFromX;
	private int stepFromY;
	private int stepToX;
	private int stepToY;
	private int stepElapsed;
	private int stepCycles = CYCLES_PER_TILE;
	private boolean stepping;
	private int dwellCycles;

	/** A transport being used by a visible creature: a walk or hop across, or a pause before a climb. */
	private WorldTransport activeTransport;
	private int transitionFromX;
	private int transitionFromY;
	private int transitionToX;
	private int transitionToY;
	private int transitionElapsed;
	private int transitionTotal;
	private boolean transitionLeap;

	/** An obstacle the creature is turning to face before it uses it. */
	private WorldTransport facingObstacle;
	private int facingCycles;

	/** Direction and tick of the last same-plane hop; see {@link #reversesLastHop}. */
	private int lastHopX;
	private int lastHopY;
	private int lastHopTick = Integer.MIN_VALUE;

	private WorldTransport queuedTransport;

	/** The way off a dead end the creature is walking to, taken whatever its cooldown. */
	private WorldTransport wayOffDeadEnd;

	/** Just let go by the player, whom it takes no notice of until it has got clear. */
	private boolean gettingClear;

	/** Where the player is, while it would rather wander somewhere away from them. */
	private WorldPoint keepingFrom;

	/** Until this tick the creature stands and looks at the player. */
	private int watchUntil = Integer.MIN_VALUE;

	/** Running from the player, at twice its usual pace. */
	@Getter
	private boolean fleeing;

	/** A friendly creature is with the player until the first of these, and leaves them be until the second. */
	private int greetingUntil = Integer.MIN_VALUE;
	private int greetAgainAt = Integer.MIN_VALUE;

	/** The trap it has gone to look at, and when it recognises it; see {@link #inspectTrap}. */
	private WorldPoint trap;
	private int recogniseAt;
	private int trapAgainAt = Integer.MIN_VALUE;
	private int noiseUntil = Integer.MIN_VALUE;

	/** Off-screen itinerary and periodic wakeup schedule for FAR tier. */
	private Itinerary itinerary;
	private int farWalked;
	private int nextFarCheck = Integer.MIN_VALUE;
	private int farFailures;

	/** Watchdog tracking stuck creatures. */
	private int failedSearches;
	private int progressX;
	private int progressY;
	private int progressTick;
	private int eddyCycles;
	private boolean reversed;

	RoamingCreature(long id, Species species, Temperament temperament, WorldPoint startTile, int orientation,
		LifeStory story)
	{
		this.id = id;
		this.species = species;
		this.temperament = temperament;
		this.story = story;
		this.random = new Random(id * 0x9E3779B97F4A7C15L);
		this.plane = startTile.getPlane();
		this.fineX = startTile.getX() * TILE + TILE / 2;
		this.fineY = startTile.getY() * TILE + TILE / 2;
		this.orientation = orientation & 2047;
		this.targetOrientation = this.orientation;
		this.dwellCycles = restCycles();
	}

	private int restCycles()
	{
		return (DWELL_MIN + random.nextInt(DWELL_SPREAD)) / species.getKind().getRestlessness();
	}

	WorldPoint currentTile()
	{
		return new WorldPoint(fineX / TILE, fineY / TILE, plane);
	}

	/**
	 * Safe tile for persistence: the end of a FAR itinerary (verified walkable
	 * ground) or the current tile when simulated locally.
	 */
	WorldPoint saveTile()
	{
		return itinerary != null ? itinerary.destination() : currentTile();
	}

	/** True while using a transport, or turning to face one: the creature may be standing on nothing. */
	boolean inTransition()
	{
		return activeTransport != null || facingObstacle != null;
	}

	void relocate(WorldPoint tile)
	{
		this.plane = tile.getPlane();
		this.fineX = tile.getX() * TILE + TILE / 2;
		this.fineY = tile.getY() * TILE + TILE / 2;
		this.path.clear();
		this.stepping = false;
		this.stepElapsed = 0;
		this.walking = false;
		this.fleeing = false;
		this.activeTransport = null;
		this.facingObstacle = null;
		this.queuedTransport = null;
		this.wayOffDeadEnd = null;
		this.itinerary = null;
		this.reversed = false;
		this.dwellCycles = restCycles();
	}

	/**
	 * Called when the client's tick counter goes backwards: everything remembered
	 * by tick would otherwise be in the far future and never expire.
	 */
	void timelineReset()
	{
		itinerary = null;
		nextFarCheck = Integer.MIN_VALUE;
		lastHopTick = Integer.MIN_VALUE;
		watchUntil = Integer.MIN_VALUE;
		greetingUntil = Integer.MIN_VALUE;
		greetAgainAt = Integer.MIN_VALUE;
		trap = null;
		trapAgainAt = Integer.MIN_VALUE;
		noiseUntil = Integer.MIN_VALUE;
		progressTick = 0;
		transportMemory.clear();
	}

	boolean farCheckDue(int tick)
	{
		return tick >= nextFarCheck;
	}

	/** True when a FAR creature has no leg to follow and must plan one, which is rationed. */
	boolean needsFarPlan(int tick)
	{
		return itinerary == null || itinerary.isFinished(tick);
	}

	void scheduleFarCheck(int tick, int interval)
	{
		if (itinerary == null || itinerary.isFinished(tick))
		{
			nextFarCheck = tick;
			return;
		}
		int slot = (int) ((id ^ (id >>> 32)) & 0x7FFFFFFF) % Math.max(1, interval);
		int next = tick + interval - (tick + slot) % Math.max(1, interval);
		nextFarCheck = Math.min(next, itinerary.getStartTick() + itinerary.getDuration());
	}

	void catchUpFar(int tick)
	{
		noteFarWalk(tick);
		if (itinerary != null && !itinerary.isFinished(tick))
		{
			this.fineX = itinerary.fineXAt(tick);
			this.fineY = itinerary.fineYAt(tick);
			this.plane = itinerary.planeAt(tick);
			int[] heading = itinerary.headingAt(tick);
			if (heading[0] != 0 || heading[1] != 0)
			{
				this.orientation = headingFor(heading[0], heading[1]);
				this.targetOrientation = this.orientation;
			}
		}
	}

	/** Adds what it has walked of its off-screen leg since the last time this was asked. */
	private void noteFarWalk(int tick)
	{
		if (itinerary != null)
		{
			int walked = itinerary.walkedBy(tick);
			story.walked(Math.max(0, walked - farWalked));
			farWalked = walked;
		}
	}

	private void follow(Itinerary next)
	{
		itinerary = next;
		farWalked = 0;
	}

	void setTier(CreatureTier now, RoamContext context, RoamPlanner planner)
	{
		if (now == tier)
		{
			return;
		}
		boolean wasFar = tier == CreatureTier.FAR;
		tier = now;

		if (now == CreatureTier.FAR)
		{
			if (activeTransport != null)
			{
				finishTransition();
			}
			else if (facingObstacle != null)
			{
				// Out of sight there is nothing to turn for: it goes straight over.
				WorldTransport facing = facingObstacle;
				facingObstacle = null;
				relocate(facing.destination());
			}
			queuedTransport = null;
			wayOffDeadEnd = null;
			path.clear();
			stepping = false;
			walking = false;
			fleeing = false;
			// Planned by the FAR loop, which rations planning: a whole roster going out of
			// view at once (entering an instance, say) must not plan in one frame.
			itinerary = null;
			nextFarCheck = Integer.MIN_VALUE;
			return;
		}

		if (wasFar)
		{
			WorldPoint resolved = itinerary != null
				? itinerary.positionAt(context.getTick())
				: currentTile();
			itinerary = null;
			WorldPoint snapped = planner == null ? resolved : planner.snapToMesh(resolved);
			relocate(snapped);
			noteUnstuck(context.getTick());
		}
	}

	/**
	 * Advances a {@link CreatureTier#FAR} creature along its current {@link Itinerary},
	 * planning a fresh leg once the previous one finishes.
	 *
	 * @return true if it planned a new leg, which the caller rations
	 */
	boolean advanceFar(RoamContext context, RoamPlanner planner)
	{
		int tick = context.getTick();
		if (itinerary != null)
		{
			if (!itinerary.isFinished(tick))
			{
				catchUpFar(tick);
				return false;
			}
			noteFarWalk(tick);
			if (itinerary.transport() != null)
			{
				story.crossedObstacle();
			}
			WorldPoint end = itinerary.destination();
			this.fineX = end.getX() * TILE + TILE / 2;
			this.fineY = end.getY() * TILE + TILE / 2;
			this.plane = end.getPlane();
			itinerary = null;
		}
		planFar(context, planner);
		return true;
	}

	private void planFar(RoamContext context, RoamPlanner planner)
	{
		if (planner == null)
		{
			return;
		}
		int tick = context.getTick();
		reversed = false;
		Itinerary next = planner.plan(currentTile(), tick, random, transportMemory, context);
		if (next != null)
		{
			follow(next);
			farFailures = 0;
		}
		else
		{
			follow(RoamPlanner.idle(currentTile(), tick, random, farFailures++));
			failedSearches++;
		}
	}

	/**
	 * Advances a {@link CreatureTier#SCENE} or {@link CreatureTier#NEAR} creature by
	 * {@code cycles} client cycles (20ms each). Path searches are paid for from
	 * the context's per-frame search budget.
	 */
	void advanceLocal(int cycles, RoamContext context)
	{
		if (cycles <= 0)
		{
			walking = false;
			return;
		}

		turnToward(cycles);

		if (facingObstacle != null)
		{
			facingCycles -= cycles;
			if (orientation != targetOrientation && facingCycles > 0)
			{
				return;
			}
			WorldTransport transport = facingObstacle;
			facingObstacle = null;
			startObstacle(transport, context);
			return;
		}

		int remaining = cycles;
		while (remaining > 0)
		{
			if (activeTransport != null)
			{
				int left = transitionTotal - transitionElapsed;
				int step = Math.min(remaining, left);
				transitionElapsed += step;
				remaining -= step;

				if (activeTransport.isLocalCrossing())
				{
					fineX = transitionFromX + (transitionToX - transitionFromX) * transitionElapsed / transitionTotal;
					fineY = transitionFromY + (transitionToY - transitionFromY) * transitionElapsed / transitionTotal;
					walking = true;
				}
				else
				{
					walking = false;
				}

				if (transitionElapsed >= transitionTotal)
				{
					finishTransition();
				}
				continue;
			}

			if (!stepping)
			{
				// Standing to look at the player: the path waits until it has looked.
				if (context.getTick() < watchUntil)
				{
					walking = false;
					return;
				}

				if (takeQueuedTransport(context))
				{
					return;
				}

				if (path.isEmpty())
				{
					walking = false;
					dwellCycles -= remaining;
					if (dwellCycles > 0)
					{
						return;
					}
					// Overshoot is discarded rather than carried forward.
					remaining = 0;

					// Not a search, so not held up by the budget: a creature halfway across
					// stepping stones has nowhere to walk and must hop on.
					if (considerTransport(context))
					{
						return;
					}
					int tileX = fineX / TILE;
					int tileY = fineY / TILE;
					if (!context.getCollision().isKnownWalkable(tileX, tileY, plane) && takeWayOut(context, true))
					{
						return;
					}
					if (!context.hasSearchBudget())
					{
						// This frame's searches are spent: stand still and try next frame.
						return;
					}
					chooseDestination(context);
					continue;
				}

				int[] next = path.peek();
				int curX = fineX / TILE;
				int curY = fineY / TILE;
				int dx = next[0] - curX;
				int dy = next[1] - curY;
				if (dx == 0 && dy == 0)
				{
					path.poll();
					continue;
				}
				if (Math.abs(dx) > 1 || Math.abs(dy) > 1
					|| !context.getCollision().canStep(curX, curY, plane, dx, dy))
				{
					// A door open when the route was planned can be shut by now.
					forgetPlans();
					fleeing = false;
					walking = false;
					dwellCycles = DWELL_MIN;
					return;
				}
				beginStep(path.poll());
			}

			int left = stepCycles - stepElapsed;
			int advance = Math.min(remaining, left);
			stepElapsed += advance;
			remaining -= advance;

			fineX = stepFromX + (stepToX - stepFromX) * stepElapsed / stepCycles;
			fineY = stepFromY + (stepToY - stepFromY) * stepElapsed / stepCycles;

			if (stepElapsed >= stepCycles)
			{
				stepping = false;
				story.walked(1);
				if (takeQueuedTransport(context))
				{
					return;
				}
				if (queuedTransport == null && !fleeing && considerTransport(context))
				{
					return;
				}
				if (path.isEmpty())
				{
					walking = false;
					fleeing = false;
					dwellCycles = restCycles();
					return;
				}
			}
		}
	}

	/**
	 * Lets a creature in view respond to the player, and to traps and nets, once per game tick. Path searches
	 * for a friendly one come out of the context's budget; the others are small, and never refused.
	 *
	 * @return true if it has just recognised a trap or net, and has something to say about it
	 */
	boolean react(WorldPoint player, RoamContext context)
	{
		if (tier != CreatureTier.SCENE || inTransition())
		{
			return false;
		}
		boolean playerHere = player != null && player.getPlane() == plane;
		if (gettingClear)
		{
			// Well beyond where it takes fright, so that only being approached again scares it.
			if (playerHere && distanceTo(player) <= CLEAR_TILES)
			{
				keepingFrom = player;
				return false;
			}
			gettingClear = false;
		}
		boolean butterfly = species.getKind() == Kind.BUTTERFLY;
		boolean shunsNet = butterfly && context.isNetOut();
		boolean shy = shunsNet || butterfly && temperament == Temperament.SCARED;
		keepingFrom = shy && playerHere ? player : null;
		boolean bolted = playerHere && (shunsNet || temperament == Temperament.SCARED) && fleeFrom(player, context);
		if (fleeing)
		{
			trap = null;
			if (bolted && shunsNet && context.getTick() >= trapAgainAt)
			{
				remembers(context.getTick());
				return true;
			}
			return false;
		}
		if (trap != null || (context.getTick() >= greetingUntil && noticesTrap(context)))
		{
			return inspectTrap(context);
		}
		if (temperament == Temperament.FRIENDLY && playerHere && !shunsNet)
		{
			greet(player, context);
		}
		return false;
	}

	/** Has it take no notice of the player until it has got clear of them. */
	void letGoGently()
	{
		gettingClear = true;
	}

	/** Now and then, sets off to look at a trap nearby. */
	private boolean noticesTrap(RoamContext context)
	{
		int tick = context.getTick();
		if (species.getKind() != Kind.LIZARD || context.getTraps() == null || tick < trapAgainAt)
		{
			return false;
		}
		WorldPoint near = context.getTraps().nearest(fineX / TILE, fineY / TILE, plane, TRAP_NOTICE_TILES);
		if (near == null || random.nextFloat() >= TRAP_CHANCE)
		{
			return false;
		}
		if (distanceTo(near) > TRAP_INSPECT_TILES)
		{
			Deque<int[]> approach = context.getPathfinder().approachPath(
				(stepping ? stepToX : fineX) / TILE, (stepping ? stepToY : fineY) / TILE, plane,
				near.getX(), near.getY(), TRAP_INSPECT_TILES);
			if (approach.isEmpty())
			{
				trapAgainAt = tick + TRAP_RETRY_TICKS;
				return false;
			}
			forgetPlans();
			path.addAll(approach);
		}
		watchUntil = Integer.MIN_VALUE;
		trap = near;
		recogniseAt = Integer.MAX_VALUE;
		return true;
	}

	/** Creeps up to a trap, looks it over, remembers the last one, and bolts. */
	private boolean inspectTrap(RoamContext context)
	{
		int tick = context.getTick();
		if (!context.getTraps().isSet(trap) || trap.getPlane() != plane)
		{
			trap = null;
			return false;
		}
		if (distanceTo(trap) > TRAP_INSPECT_TILES)
		{
			if (path.isEmpty() && !stepping)
			{
				// Something got in the way.
				trap = null;
				trapAgainAt = tick + TRAP_RETRY_TICKS;
			}
			return false;
		}
		if (recogniseAt == Integer.MAX_VALUE)
		{
			recogniseAt = tick + TRAP_INSPECT_TICKS;
		}
		if (tick < recogniseAt)
		{
			forgetPlans();
			watch(tick + LOOK_TICKS, trap);
			return false;
		}
		runFrom(trap, context);
		trap = null;
		remembers(tick);
		return true;
	}

	/** This is how it was caught last time. */
	private void remembers(int tick)
	{
		trapAgainAt = tick + TRAP_REST_TICKS + random.nextInt(TRAP_REST_TICKS);
		noiseUntil = tick + NOISE_TICKS;
		story.dodgedTrap();
	}

	/** Whether the noise it made at a trap still hangs in the air. */
	boolean isMakingNoise(int tick)
	{
		return tick < noiseUntil;
	}

	/** @return true if it has just started to run */
	private boolean fleeFrom(WorldPoint player, RoamContext context)
	{
		if (distanceTo(player) > SCARE_TILES)
		{
			return false;
		}
		if (fleeing)
		{
			int[] end = path.peekLast();
			if (end != null && WorldLayout.span(end[0] - player.getX(), end[1] - player.getY()) > SCARE_TILES)
			{
				return false;
			}
		}
		boolean wasFleeing = fleeing;
		runFrom(player, context);
		if (!fleeing)
		{
			// Cornered: it keeps its eyes on the player and waits for a gap.
			watch(context.getTick() + LOOK_TICKS, player);
			return false;
		}
		if (wasFleeing)
		{
			return false;
		}
		story.escaped();
		return true;
	}

	private void runFrom(WorldPoint threat, RoamContext context)
	{
		// The step under way is finished first, so the route starts from where it lands.
		int tileX = (stepping ? stepToX : fineX) / TILE;
		int tileY = (stepping ? stepToY : fineY) / TILE;
		Deque<int[]> escape = context.getPathfinder()
			.fleePath(tileX, tileY, plane, threat.getX(), threat.getY());
		forgetPlans();
		watchUntil = Integer.MIN_VALUE;
		path.addAll(escape);
		fleeing = !path.isEmpty();
	}

	private void greet(WorldPoint player, RoamContext context)
	{
		int tick = context.getTick();
		int distance = distanceTo(player);
		if (tick >= greetingUntil)
		{
			if (tick < greetAgainAt || distance > NOTICE_TILES || random.nextFloat() >= GREET_CHANCE)
			{
				return;
			}
			greetingUntil = tick + GREET_TICKS + random.nextInt(GREET_TICKS);
			story.visited();
			greetAgainAt = greetingUntil + GREET_REST_TICKS + random.nextInt(GREET_REST_TICKS);
		}

		if (distance <= BESIDE_TILES)
		{
			forgetPlans();
			watch(tick + LOOK_TICKS, player);
			return;
		}
		int[] end = path.peekLast();
		if (distance > NOTICE_TILES
			|| (end != null && WorldLayout.span(end[0] - player.getX(), end[1] - player.getY()) <= BESIDE_TILES))
		{
			return;
		}
		forgetPlans();
		watchUntil = Integer.MIN_VALUE;
		if (!context.hasSearchBudget())
		{
			return;
		}
		if (walkTo(player.getX(), player.getY(), context))
		{
			// Up to the player, not onto them.
			path.pollLast();
		}
		else
		{
			greetingUntil = tick;
		}
	}

	private int distanceTo(WorldPoint tile)
	{
		return WorldLayout.span(fineX / TILE - tile.getX(), fineY / TILE - tile.getY());
	}

	/** Drops wherever it was going, but not the step it is in the middle of. */
	private void forgetPlans()
	{
		path.clear();
		queuedTransport = null;
		wayOffDeadEnd = null;
	}

	/** Stops and turns to look at something until {@code untilTick}. */
	private void watch(int untilTick, WorldPoint at)
	{
		watchUntil = untilTick;
		int dx = at.getX() - fineX / TILE;
		int dy = at.getY() - fineY / TILE;
		if (!stepping && (dx != 0 || dy != 0))
		{
			targetOrientation = headingFor(dx, dy);
		}
	}

	/** Extra height for the drawn model this frame: a parabola over a hop, zero otherwise. */
	int jumpArc()
	{
		if (activeTransport == null || !transitionLeap || transitionTotal <= 0)
		{
			return 0;
		}
		float done = transitionElapsed / (float) transitionTotal;
		if (done <= 0f || done >= 1f)
		{
			return 0;
		}
		return Math.round(JUMP_ARC_HEIGHT * 4f * done * (1f - done));
	}

	boolean isStuck(int tick)
	{
		if (inTransition())
		{
			return false;
		}
		if (itinerary != null && !itinerary.isFinished(tick))
		{
			return false;
		}
		if (failedSearches >= STUCK_SEARCHES)
		{
			return true;
		}
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		if (progressTick == 0 || tick < progressTick
			|| Math.abs(tileX - progressX) + Math.abs(tileY - progressY) >= PROGRESS_TILES)
		{
			progressX = tileX;
			progressY = tileY;
			progressTick = tick;
			return false;
		}
		return tick - progressTick > STUCK_TICKS;
	}

	void noteUnstuck(int tick)
	{
		failedSearches = 0;
		farFailures = 0;
		eddyCycles = 0;
		progressTick = tick;
		progressX = fineX / TILE;
		progressY = fineY / TILE;
	}

	/**
	 * The cheap, invisible ways out of being stuck before the creature is picked up
	 * and moved: spin on the spot, back out the way it came, then re-plan.
	 *
	 * @return true if something was done about it
	 */
	boolean workFree(RoamContext context, RoamPlanner planner)
	{
		int tick = context.getTick();

		if (eddyCycles > 0)
		{
			eddyCycles--;
			targetOrientation = (orientation + 512) & 2047;
			return true;
		}

		if (!reversed && itinerary != null && !(itinerary.transport() != null && itinerary.isFinished(tick)))
		{
			Itinerary back = itinerary.reversed(tick, tick);
			if (back != null)
			{
				reversed = true;
				follow(back);
				eddyCycles = EDDY_CYCLES;
				return true;
			}
		}

		if (tier == CreatureTier.FAR)
		{
			Itinerary replanned = planner.plan(currentTile(), tick, random, transportMemory, context);
			if (replanned != null)
			{
				follow(replanned);
				noteUnstuck(tick);
				return true;
			}
			return false;
		}

		if (takeWayOut(context, true) || walkToWayOut(context))
		{
			noteUnstuck(tick);
			return true;
		}
		chooseDestination(context);
		if (!path.isEmpty() || inTransition())
		{
			noteUnstuck(tick);
			return true;
		}
		return false;
	}

	int currentPoseAnimation()
	{
		return walking ? species.getWalkAnimation() : species.getIdleAnimation();
	}

	/**
	 * Picks somewhere to go after a pause: now and then back out of a dead end,
	 * out of a crowded region by transport, otherwise a walk nearby.
	 */
	private void chooseDestination(RoamContext context)
	{
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		context.clearSearchRefused();

		if (headHome(context))
		{
			failedSearches = 0;
			return;
		}

		if (context.crowdedRegion(tileX, tileY, plane) && seekNearbyTransport(context))
		{
			failedSearches = 0;
			return;
		}

		boolean settleForCompany = failedSearches >= LONELY_SEARCHES;
		Deque<int[]> found = context.spendSearch(WANDER_COST)
			? context.getPathfinder().wanderPath(tileX, tileY, plane, new RoamBounds(
				context.getCollision(),
				plane,
				tileX,
				tileY,
				// Only a preference: in a crowd, somewhere close to another is better than nowhere.
				(x, y) -> !settleForCompany
					&& (context.nearAnotherCreature(x, y, plane, tileX, tileY) || leadsToPlayer(x, y))
			), random)
			: new ArrayDeque<>();
		if (!found.isEmpty())
		{
			path.addAll(found);
			failedSearches = 0;
			return;
		}

		if (context.isSearchRefused())
		{
			// Out of budget, not out of places to go: try again shortly.
			dwellCycles = DWELL_MIN;
			return;
		}

		// Nowhere to walk. Twice in a row on a floor too small to wander is a dead end
		// rather than bad luck, and only then is the way back taken: going back
		// whenever a search failed had creatures bouncing up and down ladders.
		failedSearches++;
		if (failedSearches >= 2
			&& context.enclosedArea(tileX, tileY, plane) < PENNED_TILES
			&& (takeWayOut(context, false) || walkToWayOut(context)))
		{
			failedSearches = 0;
			return;
		}
		dwellCycles = restCycles();
	}

	/** Whether going there would end up near the player it is keeping from, or take it back past them. */
	private boolean leadsToPlayer(int x, int y)
	{
		if (keepingFrom == null)
		{
			return false;
		}
		int fromX = fineX / TILE;
		int fromY = fineY / TILE;
		int steps = Math.max(1, WorldLayout.span(x - fromX, y - fromY));
		// While still getting clear it starts out near them, so only where it ends up matters.
		for (int step = gettingClear ? steps : 1; step <= steps; step++)
		{
			int atX = fromX + (x - fromX) * step / steps;
			int atY = fromY + (y - fromY) * step / steps;
			if (WorldLayout.span(atX - keepingFrom.getX(), atY - keepingFrom.getY()) <= CLEAR_TILES)
			{
				return true;
			}
		}
		return false;
	}

	/** Heads for a transport out of a region it shares with other creatures. */
	private boolean seekNearbyTransport(RoamContext context)
	{
		TransportNetwork network = context.getTransports();
		if (network == null)
		{
			return false;
		}
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		int tick = context.getTick();

		List<WorldTransport> near = new ArrayList<>();
		network.near(tileX, tileY, TRANSPORT_SEEK_RADIUS, near);
		Collections.shuffle(near, random);

		int tries = 0;
		for (WorldTransport transport : near)
		{
			if (transport.getFromPlane() != plane
				|| transportMemory.onCooldown(transport, tick)
				|| !context.getAbilities().canUse(transport)
				|| !arrivesSomewhereKnown(transport, context))
			{
				continue;
			}
			float onward = context.wayOnAppeal(transport);
			if (onward < 1f && random.nextFloat() >= onward)
			{
				continue;
			}
			float appeal = context.appeal(tileX, tileY, plane,
				transport.getToX(), transport.getToY(), transport.getToPlane());
			if (appeal < 1f && random.nextFloat() >= appeal)
			{
				continue;
			}
			// Asked after the rolls, which turn most choices down for less: it floods.
			if (!context.mayEnter(transport))
			{
				continue;
			}
			if (tileX == transport.getFromX() && tileY == transport.getFromY())
			{
				take(transport, context);
				return true;
			}
			if (walkTo(transport.getFromX(), transport.getFromY(), context))
			{
				queuedTransport = transport;
				wayOffDeadEnd = null;
				return true;
			}
			if (++tries >= SEEK_TRIES || !context.hasSearchBudget())
			{
				break;
			}
		}
		return false;
	}

	/**
	 * Rolls for a transport near the tile just entered and takes it if the roll
	 * wins: a quarter less likely for each tile away, and more or less likely by
	 * where it leads. On a stepping stone the next hop is taken without a roll.
	 *
	 * @return true if it used or set off for one, stopping this frame's movement
	 */
	private boolean considerTransport(RoamContext context)
	{
		TransportNetwork network = context.getTransports();
		if (network == null || network.size() == 0)
		{
			return false;
		}

		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		int tick = context.getTick();

		// Somewhere it cannot walk off but the network can: mid-river on a stone.
		boolean stranded = !context.getCollision().isKnownWalkable(tileX, tileY, plane)
			&& (network.isStone(tileX, tileY, plane) || !walkableBeside(tileX, tileY, context));

		WorldTransport wayBack = null;
		Set<Integer> cameFrom = null;
		int mayGoBack = -1;

		for (int dx = -TRANSPORT_REACH; dx <= TRANSPORT_REACH; dx++)
		{
			for (int dy = -TRANSPORT_REACH; dy <= TRANSPORT_REACH; dy++)
			{
				int x = tileX + dx;
				int y = tileY + dy;
				int distance = Math.abs(dx) + Math.abs(dy);
				if (distance > TRANSPORT_REACH || !network.hasOrigin(x, y))
				{
					continue;
				}

				for (WorldTransport transport : network.from(x, y))
				{
					if (transport.getFromPlane() != plane
						|| transportMemory.onCooldown(transport, tick)
						|| !arrivesSomewhereKnown(transport, context)
						|| !context.getAbilities().canUse(transport))
					{
						continue;
					}

					if (!stranded)
					{
						if (mayGoBack < 0)
						{
							mayGoBack = mayGoBack(tileX, tileY, context) ? 1 : 0;
						}
						if (transportMemory.restingFromTransports(tick) && mayGoBack == 0)
						{
							continue;
						}
						float chance = TRANSPORT_CHANCE
							* (TRANSPORT_REACH + 1 - distance) / (TRANSPORT_REACH + 1)
							* context.appeal(tileX, tileY, plane,
								transport.getToX(), transport.getToY(), transport.getToPlane());
						if (random.nextFloat() >= chance)
						{
							continue;
						}
						if (!context.mayEnter(transport))
						{
							continue;
						}
						if (mayGoBack == 0)
						{
							if (cameFrom == null)
							{
								cameFrom = context.spacesLeft(tileX, tileY, plane, transportMemory);
							}
							if (context.leadsInto(cameFrom, transport))
							{
								continue;
							}
						}
						float onward = context.wayOnAppeal(transport);
						if (onward < 1f && random.nextFloat() >= onward)
						{
							continue;
						}
					}

					// Only ever taken from its own starting tile: the reach is for noticing
					// a shortcut walked past, not for using one from across the clearing.
					if (tileX != transport.getFromX() || tileY != transport.getFromY())
					{
						if (stranded)
						{
							continue;
						}
						if (walkTo(transport.getFromX(), transport.getFromY(), context))
						{
							queuedTransport = transport;
							wayOffDeadEnd = null;
							return true;
						}
						continue;
					}

					// Mid-crossing, the hop back is a last resort, or creatures turn round on the
					// middle stone and hop back where they began.
					if (stranded && reversesLastHop(transport, tick))
					{
						if (wayBack == null)
						{
							wayBack = transport;
						}
						continue;
					}

					take(transport, context);
					return true;
				}
			}
		}
		if (wayBack != null)
		{
			take(wayBack, context);
			return true;
		}
		return false;
	}

	/** Whether a creature here may go back the way it came: in a crowd, or penned in. */
	private boolean mayGoBack(int tileX, int tileY, RoamContext context)
	{
		return context.crowdedRegion(tileX, tileY, plane)
			|| context.enclosedArea(tileX, tileY, plane) < PENNED_TILES;
	}

	private boolean walkableBeside(int tileX, int tileY, RoamContext context)
	{
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				if ((dx != 0 || dy != 0) && context.getCollision().isKnownWalkable(tileX + dx, tileY + dy, plane))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** True if this transport would take the creature back against the hop it has just made. */
	private boolean reversesLastHop(WorldTransport transport, int tick)
	{
		if (lastHopTick == Integer.MIN_VALUE || tick - lastHopTick > CROSSING_TICKS
			|| transport.getFromPlane() != transport.getToPlane())
		{
			return false;
		}
		int dx = transport.getToX() - transport.getFromX();
		int dy = transport.getToY() - transport.getFromY();
		return dx * lastHopX + dy * lastHopY < 0;
	}

	/**
	 * Now and then, from somewhere it knows no way out of, heads back the way it
	 * came in.
	 *
	 * @return true if this frame's decision was made (set off, or searched and paused)
	 */
	private boolean headHome(RoamContext context)
	{
		RoamPlanner planner = context.getPlanner();
		if (planner == null || random.nextFloat() >= RoamPlanner.HOMEWARD_CHANCE)
		{
			return false;
		}
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		WorldTransport home = planner.wayHome(tileX, tileY, plane, context.getTick(), transportMemory, random);
		if (home == null)
		{
			return false;
		}
		if (tileX == home.getFromX() && tileY == home.getFromY())
		{
			take(home, context);
			return true;
		}
		if (walkTo(home.getFromX(), home.getFromY(), context))
		{
			queuedTransport = home;
			// Taken on arrival whatever its cooldown, as the way off a dead end is.
			wayOffDeadEnd = home;
		}
		else
		{
			// Searched and found no way: look again after a pause.
			dwellCycles = restCycles();
		}
		return true;
	}

	private boolean takeWayOut(RoamContext context, boolean evenBack)
	{
		TransportNetwork network = context.getTransports();
		if (network == null)
		{
			return false;
		}
		WorldTransport fresh = null;
		WorldTransport back = null;
		for (WorldTransport transport : network.from(fineX / TILE, fineY / TILE))
		{
			if (transport.getFromPlane() != plane
				|| !arrivesSomewhereKnown(transport, context)
				|| !context.getAbilities().canUse(transport))
			{
				continue;
			}
			if (!transportMemory.onCooldown(transport, context.getTick()))
			{
				if (context.mayEnter(transport))
				{
					take(transport, context);
					return true;
				}
				if (fresh == null)
				{
					fresh = transport;
				}
			}
			else if (back == null)
			{
				back = transport;
			}
		}
		if (fresh != null)
		{
			take(fresh, context);
			return true;
		}
		if (back != null && evenBack)
		{
			leaveDeadEnd(back, context);
			return true;
		}
		return false;
	}

	/**
	 * Walks to the nearest way off a floor it can find nowhere to walk on, and
	 * takes it, even the way it came. That way is then on its long cooldown both
	 * ways, so the creature does not climb straight back.
	 */
	private boolean walkToWayOut(RoamContext context)
	{
		TransportNetwork network = context.getTransports();
		if (network == null)
		{
			return false;
		}
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		WorldTransport best = null;
		int bestSpan = Integer.MAX_VALUE;
		WorldTransport fallback = null;
		int fallbackSpan = Integer.MAX_VALUE;

		for (int dx = -WAY_OUT_REACH; dx <= WAY_OUT_REACH; dx++)
		{
			for (int dy = -WAY_OUT_REACH; dy <= WAY_OUT_REACH; dy++)
			{
				int dist = WorldLayout.span(dx, dy);
				if (dist >= bestSpan)
				{
					continue;
				}
				for (WorldTransport transport : network.from(tileX + dx, tileY + dy))
				{
					if (transport.getFromPlane() != plane
						|| !arrivesSomewhereKnown(transport, context)
						|| !context.getAbilities().canUse(transport))
					{
						continue;
					}
					if (!transportMemory.onCooldown(transport, context.getTick()) && context.mayEnter(transport))
					{
						best = transport;
						bestSpan = dist;
						break;
					}
					if (dist < fallbackSpan)
					{
						fallback = transport;
						fallbackSpan = dist;
					}
				}
			}
		}
		if (best == null)
		{
			best = fallback;
			bestSpan = fallbackSpan;
		}
		if (best == null)
		{
			return false;
		}
		if (bestSpan == 0)
		{
			leaveDeadEnd(best, context);
			return true;
		}
		if (walkTo(best.getFromX(), best.getFromY(), context))
		{
			queuedTransport = best;
			wayOffDeadEnd = best;
			return true;
		}
		return false;
	}

	/** Takes the way off a dead end and puts it on the long cooldown, so it is not climbed straight back. */
	private void leaveDeadEnd(WorldTransport transport, RoamContext context)
	{
		wayOffDeadEnd = null;
		take(transport, context);
		transportMemory.used(transport, context.getTick());
	}

	private boolean takeQueuedTransport(RoamContext context)
	{
		if (queuedTransport == null)
		{
			return false;
		}
		int tileX = fineX / TILE;
		int tileY = fineY / TILE;
		if (tileX != queuedTransport.getFromX() || tileY != queuedTransport.getFromY())
		{
			if (path.isEmpty() && !stepping)
			{
				queuedTransport = null;
				wayOffDeadEnd = null;
			}
			return false;
		}
		WorldTransport transport = queuedTransport;
		queuedTransport = null;

		if (transport == wayOffDeadEnd)
		{
			leaveDeadEnd(transport, context);
			return true;
		}
		wayOffDeadEnd = null;
		if (transportMemory.onCooldown(transport, context.getTick())
			|| !context.getAbilities().canUse(transport))
		{
			return false;
		}
		take(transport, context);
		return true;
	}

	/**
	 * Uses a transport. An open door is simply walked through; anything else is
	 * turned to face first when it is a crossing on the same floor, so a creature
	 * arriving at a stile the other way round does not cross it backwards.
	 */
	private void take(WorldTransport transport, RoamContext context)
	{
		if (standsOpen(transport, context) && walkTo(transport.getToX(), transport.getToY(), context))
		{
			transportMemory.walkedThrough(transport, context.getTick());
			return;
		}

		int dx = transport.getToX() - transport.getFromX();
		int dy = transport.getToY() - transport.getFromY();
		int tick = context.getTick();
		boolean hopping = lastHopTick != Integer.MIN_VALUE && tick >= lastHopTick && tick - lastHopTick <= CROSSING_TICKS;
		boolean crossing = transport.getFromPlane() == transport.getToPlane() && WorldLayout.span(dx, dy) <= FACE_REACH;
		if (tier == CreatureTier.SCENE && (dx != 0 || dy != 0) && crossing && !hopping)
		{
			int heading = headingFor(dx, dy);
			if (Math.abs(((heading - orientation + 1024) & 2047) - 1024) > FACE_FIRST_OFF)
			{
				facingObstacle = transport;
				targetOrientation = heading;
				facingCycles = FACE_MOST_CYCLES;
				path.clear();
				stepping = false;
				walking = false;
				return;
			}
		}
		startObstacle(transport, context);
	}

	private void startObstacle(WorldTransport transport, RoamContext context)
	{
		int tick = context.getTick();
		if (transport.getFromPlane() == transport.getToPlane())
		{
			lastHopX = transport.getToX() - transport.getFromX();
			lastHopY = transport.getToY() - transport.getFromY();
			lastHopTick = tick;
		}
		transportMemory.used(transport, tick, cooldownFor(transport, context));
		path.clear();
		stepping = false;
		story.crossedObstacle();
		if (transport.isLocalCrossing())
		{
			story.walked(WorldLayout.span(lastHopX, lastHopY));
		}

		if (tier != CreatureTier.SCENE)
		{
			relocate(transport.destination());
			return;
		}

		activeTransport = transport;
		transitionFromX = fineX;
		transitionFromY = fineY;
		transitionToX = transport.getToX() * TILE + TILE / 2;
		transitionToY = transport.getToY() * TILE + TILE / 2;
		transitionElapsed = 0;
		transitionLeap = false;

		if (transport.isLocalCrossing())
		{
			// At walking pace or slower, never faster: a long log or bridge takes as long
			// as walking it would.
			int span = Math.max(1, WorldLayout.span(
				transport.getToX() - transport.getFromX(),
				transport.getToY() - transport.getFromY()));
			transitionTotal = Math.max(span, transport.getDuration()) * CYCLES_PER_TILE;
			targetOrientation = headingFor(transitionToX - transitionFromX, transitionToY - transitionFromY);
			orientation = targetOrientation;
			walking = true;
			// A hop over water or a gap is an arc, not a slide along the ground.
			int archetype = transport.getArchetype();
			transitionLeap = span >= 2 && (archetype == WorldTransport.ARCHETYPE_JUMP
				|| archetype == WorldTransport.ARCHETYPE_DITCH
				|| (archetype == WorldTransport.ARCHETYPE_NONE
					&& context.getTransports().isStone(transport.getFromX(), transport.getFromY(), plane)));
		}
		else
		{
			// Creatures have no climbing animation: a short pause at the foot, then up or down.
			transitionTotal = Math.max(15, Math.min(45, Math.max(1, transport.getDuration()) * 15));
			walking = false;
		}
	}

	private void finishTransition()
	{
		WorldTransport done = activeTransport;
		activeTransport = null;
		transitionLeap = false;
		walking = false;
		if (done != null)
		{
			plane = done.getToPlane();
			fineX = done.getToX() * TILE + TILE / 2;
			fineY = done.getToY() * TILE + TILE / 2;
		}
		dwellCycles = DWELL_MIN + random.nextInt(DWELL_SPREAD / 2);
	}

	private boolean standsOpen(WorldTransport transport, RoamContext context)
	{
		int x = transport.getFromX();
		int y = transport.getFromY();
		int toX = transport.getToX();
		int toY = transport.getToY();
		if (transport.getArchetype() != WorldTransport.ARCHETYPE_DOOR
			|| transport.getFromPlane() != transport.getToPlane()
			|| WorldLayout.span(toX - x, toY - y) > OPEN_DOOR_SPAN
			|| (x == toX && y == toY))
		{
			return false;
		}
		while (x != toX || y != toY)
		{
			int dx = Integer.signum(toX - x);
			int dy = Integer.signum(toY - y);
			if (!context.getCollision().canStep(x, y, transport.getFromPlane(), dx, dy))
			{
				return false;
			}
			x += dx;
			y += dy;
		}
		return true;
	}

	private int cooldownFor(WorldTransport transport, RoamContext context)
	{
		int x = transport.getToX();
		int y = transport.getToY();
		int toPlane = transport.getToPlane();
		if (!context.getCollision().isKnownWalkable(x, y, toPlane))
		{
			return TransportMemory.COOLDOWN_TICKS;
		}
		int room = Math.min(context.enclosedArea(x, y, toPlane),
			context.enclosedArea(fineX / TILE, fineY / TILE, plane));
		float share = Math.min(1f, room / (float) RoamContext.OPEN_AREA);
		int floor = room < PENNED_TILES ? PENNED_COOLDOWN_TICKS : MIN_COOLDOWN_TICKS;
		return Math.max(floor, Math.round(TransportMemory.COOLDOWN_TICKS * share));
	}

	private boolean arrivesSomewhereKnown(WorldTransport transport, RoamContext context)
	{
		if (context.getCollision().isKnownWalkable(transport.getToX(), transport.getToY(), transport.getToPlane()))
		{
			return true;
		}
		return context.getTransports().leadsToGround(
			transport.getToX(), transport.getToY(), transport.getToPlane(),
			transport.getFromX(), transport.getFromY(), transport.getFromPlane(),
			TransportNetwork.CHAIN_HOPS,
			context.getAbilities()::canUse,
			context.getCollision()::isKnownWalkable
		);
	}

	private boolean walkTo(int goalX, int goalY, RoamContext context)
	{
		int tileX = (stepping ? stepToX : fineX) / TILE;
		int tileY = (stepping ? stepToY : fineY) / TILE;
		if (tileX == goalX && tileY == goalY)
		{
			path.clear();
			return true;
		}
		if (!context.spendSearch(FIND_PATH_COST))
		{
			return false;
		}
		path.clear();
		path.addAll(context.getPathfinder().findPath(tileX, tileY, plane, goalX, goalY,
			new RoamBounds(context.getCollision(), plane, tileX, tileY)));
		return !path.isEmpty();
	}

	private void beginStep(int[] tile)
	{
		stepFromX = fineX;
		stepFromY = fineY;
		stepToX = tile[0] * TILE + TILE / 2;
		stepToY = tile[1] * TILE + TILE / 2;
		stepElapsed = 0;
		stepCycles = fleeing ? CYCLES_PER_TILE / 2 : CYCLES_PER_TILE;
		stepping = true;
		walking = true;
		targetOrientation = headingFor(stepToX - stepFromX, stepToY - stepFromY);
	}

	private void turnToward(int cycles)
	{
		if (orientation == targetOrientation)
		{
			return;
		}
		int delta = ((targetOrientation - orientation + 1024) & 2047) - 1024;
		int maxTurn = TURN_PER_CYCLE * cycles;
		if (Math.abs(delta) <= maxTurn)
		{
			orientation = targetOrientation;
		}
		else
		{
			orientation = (orientation + Integer.signum(delta) * maxTurn) & 2047;
		}
	}

	static int headingFor(int dx, int dy)
	{
		if (dx == 0 && dy == 0)
		{
			return 0;
		}
		return (int) (1024 + Math.round(Math.atan2(dx, dy) / Math.PI * 1024)) & 2047;
	}

	static boolean isInScene(WorldView wv, int localX, int localY)
	{
		return localX >= 0 && localY >= 0
			&& localX < wv.getSizeX() * TILE
			&& localY < wv.getSizeY() * TILE;
	}
}
