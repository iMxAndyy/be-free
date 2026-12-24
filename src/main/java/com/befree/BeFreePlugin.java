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

import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemContainer;
import net.runelite.api.Model;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SoundEffectID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

/**
 * Gives the lizards and salamanders the player releases a life of their own: each one stays in the
 * world, wandering all over it, whether or not anyone is there to see.
 *
 * <p>Everything here runs on the client thread, apart from {@link #startUp}, {@link #shutDown} and
 * loading the bundled maps.
 */
@Slf4j
@PluginDescriptor(
	name = "Be Free",
	description = "Lizards, butterflies, letveks and clockwork toys you release stay in the world and roam free",
	tags = {"hunter", "lizard", "salamander", "butterfly", "moth", "letvek", "toy", "release", "roam", "cosmetic", "npc"}
)
public class BeFreePlugin extends Plugin
{
	private static final int SAVE_INTERVAL_TICKS = 200;
	private static final int SAVE_SOON_TICKS = 2;
	private static final int CENSUS_REFRESH_TICKS = 10;
	private static final int FAR_CHECK_INTERVAL_TICKS = 5;
	private static final int NEAR_DISTANCE_TILES = 128;

	/** Off-screen legs planned per tick: many going out of view at once must not all plan in one frame. */
	private static final int FAR_PLANS_PER_TICK = 6;

	/** Path search cost allowed per frame, and per tick for friendly and stuck creatures. */
	private static final int SEARCH_BUDGET_PER_FRAME = 8;
	private static final int SEARCH_BUDGET_PER_TICK = 8;

	private static final String CATCH = "Catch";

	/** The game stops showing NPCs not far beyond this. */
	private static final int NPC_VIEW_TILES = 13;

	/** How far away a creature can be heard. */
	private static final int NOISE_RANGE_TILES = 10;

	/** A longer gap than this between frames, in client cycles, is a pause and not time to make up. */
	private static final int MOST_ELAPSED_CYCLES = 200;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private ConfigManager configManager;

	@Inject
	private BeFreeConfig config;

	@Inject
	private CreatureModelFactory modelFactory;

	@Inject
	private WorldMesh worldMesh;

	@Inject
	private LiveCollisionMap collisionMap;

	@Inject
	private TransportNetwork transportNetwork;

	@Inject
	private PlayerAbilities abilities;

	@Inject
	private CreatureCensus census;

	@Inject
	private CreaturePathfinder pathfinder;

	@Inject
	private RoamPlanner planner;

	@Inject
	private CreatureStore store;

	@Inject
	private PlaceNames placeNames;

	@Inject
	private CreatureNames creatureNames;

	@Inject
	private MouseManager mouseManager;

	@Inject
	private TrapWatcher traps;

	@Inject
	private CreatureMenu creatureMenu;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private CreatureOverlay creatureOverlay;

	@Inject
	private InfoWindow infoWindow;

	/** Oldest first. */
	@Getter(AccessLevel.PACKAGE)
	private final List<RoamingCreature> creatures = new ArrayList<>();

	/** Saved by a newer version than this one: kept, so that going back to it brings them back. */
	private final List<CreatureStore.SavedCreature> unknownCreatures = new ArrayList<>();

	private final ReleaseTracker releases = new ReleaseTracker();
	private final ToyTracker toys = new ToyTracker();
	private final CatchTracker catches = new CatchTracker();
	private final TileMap occupancy = new TileMap(64);
	private final Random random = new Random();

	/** The creature whose info is being shown, or null. */
	@Getter(AccessLevel.PACKAGE)
	private RoamingCreature selected;

	private RoamContext roamContext;

	/** Loads the bundled maps the first time the plugin is turned on; they are kept after that. */
	private CompletableFuture<Void> mapsLoading;

	/** Whether the player has the plugin turned on. */
	private volatile boolean enabled;

	/** Whether it is ready to work: turned on, with the maps loaded. Client thread only. */
	private boolean running;

	/** The game account the creatures belong to, or null when none are loaded. */
	private String account;

	private int lastGameCycle = -1;
	private int lastTick = -1;
	private int lastNoise;

	/** The last butterfly the player set about catching. */
	private int lastCatchIndex = CatchTracker.UNKNOWN;
	private int saveAt = -1;
	private int ticksSinceSave;
	private int ticksSinceCensus;

	@Provides
	BeFreeConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BeFreeConfig.class);
	}

	@Override
	protected void startUp()
	{
		enabled = true;
		if (mapsLoading == null || mapsLoading.isCompletedExceptionally())
		{
			mapsLoading = CompletableFuture.runAsync(this::loadMaps, executor);
		}
		mapsLoading.whenComplete((done, problem) ->
		{
			if (problem != null)
			{
				log.warn("Could not load the maps creatures walk by", problem);
				return;
			}
			clientThread.invokeLater(this::begin);
		});
	}

	@Override
	protected void shutDown()
	{
		enabled = false;
		// Later, like begin(), so that turning it off and on again keeps the two in order.
		clientThread.invokeLater(this::end);
	}

	private void loadMaps()
	{
		long started = System.currentTimeMillis();
		worldMesh.load();
		transportNetwork.load();
		placeNames.load();
		creatureNames.load();
		worldMesh.admitTransportEnds(transportNetwork.all());
		worldMesh.linkSpaces(WaysBack.MAINLAND_X, WaysBack.MAINLAND_Y, 0);
		log.debug("Maps loaded in {} ms", System.currentTimeMillis() - started);
	}

	private void begin()
	{
		if (!enabled || running)
		{
			return;
		}
		running = true;
		roamContext = new RoamContext(collisionMap, pathfinder, transportNetwork, abilities);
		roamContext.setCensus(census);
		roamContext.setPlanner(planner);
		roamContext.setOccupancy(occupancy);
		roamContext.setTraps(traps);
		lastGameCycle = -1;
		lastTick = -1;
		collisionMap.sceneChanged();
		WorldView view = client.getTopLevelWorldView();
		if (client.getGameState() == GameState.LOGGED_IN && view != null)
		{
			traps.scan(view.getScene());
		}
		overlayManager.add(creatureOverlay);
		overlayManager.add(infoWindow);
		infoWindow.restorePlace();
		mouseManager.registerMouseListener(infoWindow.getMouse());
		loadAccount();
	}

	private void end()
	{
		if (!running)
		{
			return;
		}
		setFree(toys.takeAll());
		saveCreatures();
		clearCreatures();
		running = false;
		overlayManager.remove(creatureOverlay);
		mouseManager.unregisterMouseListener(infoWindow.getMouse());
		overlayManager.remove(infoWindow);
		traps.clear();
		releases.clear();
		catches.clear();
		occupancy.clear();
		collisionMap.clear();
		modelFactory.clear();
		abilities.forgetQuests();
		planner.forgetWaysBack();
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			if (running)
			{
				// The settings are already the new profile's: saving now would put these creatures in it.
				clearCreatures();
				loadAccount();
			}
		});
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			if (running)
			{
				abilities.forgetQuests();
				planner.forgetWaysBack();
				loadAccount();
			}
		});
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (running)
		{
			NPC npc = event.getMenuEntry().getNpc();
			if (npc != null && CATCH.equals(event.getMenuOption()))
			{
				lastCatchIndex = npc.getIndex();
			}
			releases.clicked(event.getMenuOption(), event.getItemId(), this::countHeld, client.getTickCount());
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (!running || event.getContainerId() != InventoryID.INV)
		{
			return;
		}
		for (Species species : releases.inventoryChanged(event.getItemContainer()::count, client.getTickCount()))
		{
			if (species.getKind() == Kind.TOY && client.getLocalPlayer() != null)
			{
				toys.released(species, client.getLocalPlayer().getWorldLocation(), client.getTickCount());
			}
			else
			{
				if (species.getKind() == Kind.BUTTERFLY)
				{
					catches.releasedFromJar(species, client.getTickCount());
				}
				setFree(species, playerTile());
			}
		}
		toys.inventoryChanged(event.getItemContainer()::count, client.getTickCount());
	}

	private int countHeld(int itemId)
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		return inventory == null ? 0 : inventory.count(itemId);
	}

	private void setFree(List<ToyTracker.Freed> freed)
	{
		for (ToyTracker.Freed toy : freed)
		{
			setFree(toy.getSpecies(), toy.getTile());
		}
	}

	/** @param here where it was let go, or null if that is not a place in the world */
	private void setFree(Species species, WorldPoint here)
	{
		loadAccount();
		int most = maximum(species.getKind());
		if (account == null || most == 0)
		{
			log.debug("{} was released with nobody logged in, or with its kind turned off", species);
			return;
		}
		makeRoom(species.getKind(), most);

		WorldPoint tile = here == null ? null : planner.snapToMesh(here);
		if (tile == null || !planner.isSafe(tile.getX(), tile.getY(), tile.getPlane()))
		{
			// In a house or at sea, say: that is not a place in the world, so it starts out in one.
			census.recount(creatures);
			tile = planner.pickScatterTile(here, census, random);
		}
		Player player = client.getLocalPlayer();
		LifeStory story = new LifeStory();
		story.setReleasedAt(System.currentTimeMillis());
		story.setReleasedX(tile.getX());
		story.setReleasedY(tile.getY());
		story.setReleasedPlane(tile.getPlane());
		RoamingCreature creature = new RoamingCreature(
			random.nextLong(), species, Temperament.pick(random), tile,
			player == null ? 0 : player.getCurrentOrientation(), story);
		creature.setName(pickName());
		if (species.getKind() == Kind.BUTTERFLY)
		{
			creature.letGoGently();
		}
		creatures.add(creature);
		saveAt = client.getTickCount() + SAVE_SOON_TICKS;
		log.debug("Released {} {}, {}, at {}; {} now free",
			species, creature.getId(), creature.getTemperament(), tile, creatures.size());
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		traps.spawned(event.getGameObject());
		collisionMap.passabilityChanged(event.getTile().getWorldLocation());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		traps.despawned(event.getGameObject());
		collisionMap.passabilityChanged(event.getTile().getWorldLocation());
	}

	@Subscribe
	public void onWallObjectSpawned(WallObjectSpawned event)
	{
		collisionMap.passabilityChanged(event.getTile().getWorldLocation());
	}

	@Subscribe
	public void onWallObjectDespawned(WallObjectDespawned event)
	{
		collisionMap.passabilityChanged(event.getTile().getWorldLocation());
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (!running)
		{
			return;
		}
		switch (event.getGameState())
		{
			case LOADING:
				traps.clear();
				detachAllRenderers();
				lastGameCycle = -1;
				break;
			case LOGGED_IN:
				collisionMap.sceneChanged();
				loadAccount();
				break;
			case LOGIN_SCREEN:
			case HOPPING:
				// Whatever toys were still running about have wound down by the next login.
				setFree(toys.takeAll());
				saveCreatures();
				detachAllRenderers();
				releases.clear();
		catches.clear();
				abilities.forgetQuests();
				planner.forgetWaysBack();
				lastGameCycle = -1;
				break;
			default:
				break;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!running || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		loadAccount();

		collisionMap.harvestLoadedRegions();
		int[] fresh = collisionMap.takeFreshRegions();
		if (fresh.length > 0 && worldMesh.joinWhereWalked(collisionMap, fresh) > 0)
		{
			worldMesh.linkSpaces(WaysBack.MAINLAND_X, WaysBack.MAINLAND_Y, 0);
		}

		int tick = client.getTickCount();
		if (tick < lastTick)
		{
			// The tick counter started again: everything stamped by tick would never expire.
			for (RoamingCreature creature : creatures)
			{
				creature.timelineReset();
			}
			roamContext.timelineReset();
			releases.clear();
		catches.clear();
			toys.clear();
			if (saveAt >= 0)
			{
				saveAt = tick;
			}
		}
		lastTick = tick;
		roamContext.setTick(tick);
		roamContext.setSearchBudget(SEARCH_BUDGET_PER_TICK);

		if (++ticksSinceCensus >= CENSUS_REFRESH_TICKS)
		{
			ticksSinceCensus = 0;
			census.recount(creatures);
		}

		setFree(toys.takeFreed(tick));
		finishCatches(tick);
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		roamContext.setNetOut(worn != null
			&& (worn.contains(ItemID.HUNTING_BUTTERFLY_NET) || worn.contains(ItemID.II_MAGIC_BUTTERFLY_NET)));

		int plansLeft = FAR_PLANS_PER_TICK;
		WorldPoint player = playerTile();
		for (RoamingCreature creature : creatures)
		{
			if (creature.getTier() == CreatureTier.FAR && creature.farCheckDue(tick)
				&& (!creature.needsFarPlan(tick) || plansLeft > 0))
			{
				if (creature.advanceFar(roamContext, planner))
				{
					plansLeft--;
				}
				creature.scheduleFarCheck(tick, FAR_CHECK_INTERVAL_TICKS);
			}

			plansLeft = rescueIfStuck(creature, tick, plansLeft);

			if (creature.react(player, roamContext))
			{
				makeNoise(creature, tick);
			}
		}
		updateInfo();

		if ((saveAt >= 0 && tick >= saveAt) || ++ticksSinceSave >= SAVE_INTERVAL_TICKS)
		{
			saveCreatures();
		}
	}

	/** Butterflies caught without a jar are never in the inventory: only a message tells of them. */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// Only the game's own messages, and not a player saying the same.
		if (!running || event.getType() != ChatMessageType.SPAM && event.getType() != ChatMessageType.GAMEMESSAGE)
		{
			return;
		}
		Species species = ReleaseTracker.caughtAndReleased(Text.removeTags(event.getMessage()));
		if (species != null)
		{
			catches.caught(species, lastCatchIndex, client.getTickCount());
			lastCatchIndex = CatchTracker.UNKNOWN;
		}
	}

	private void finishCatches(int tick)
	{
		Player player = client.getLocalPlayer();
		WorldView view = client.getTopLevelWorldView();
		if (player == null || view == null)
		{
			return;
		}
		for (Species species : catches.takeFinished(tick, player.getAnimation() != -1,
			index -> view.npcs().byIndex(index) != null))
		{
			setFree(species, playerTile());
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		if (running)
		{
			NPC npc = event.getNpc();
			toys.spawned(npc.getIndex(), npc.getId(), npc.getWorldLocation(), client.getTickCount());
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		if (running)
		{
			NPC npc = event.getNpc();
			Player player = client.getLocalPlayer();
			boolean inView = player != null
				&& player.getWorldLocation().distanceTo(npc.getWorldLocation()) < NPC_VIEW_TILES;
			toys.despawned(npc.getIndex(), npc.getWorldLocation(), inView, client.getTickCount());
		}
	}

	/** The squeak of being caught in a net, as it remembers. One at a time, however many are scared. */
	private void makeNoise(RoamingCreature creature, int tick)
	{
		log.debug("Creature {} recognised a trap or net at {}", creature.getId(), creature.currentTile());
		WorldView view = client.getTopLevelWorldView();
		if (config.trapNoises() && creature.getSpecies().getKind() == Kind.LIZARD && view != null && tick != lastNoise)
		{
			lastNoise = tick;
			WorldPoint at = creature.currentTile();
			client.playSoundEffect(SoundEffectID.SALAMANDER_HIT,
				at.getX() - view.getBaseX(), at.getY() - view.getBaseY(), NOISE_RANGE_TILES);
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BeFreeConfig.GROUP.equals(event.getGroup()) && "ownColours".equals(event.getKey()))
		{
			clientThread.invokeLater(() ->
			{
				// They are drawn afresh, in the other colours, on the next frame.
				modelFactory.clear();
				creatures.forEach(this::detachRenderer);
			});
		}
	}

	@Subscribe
	public void onPostMenuSort(PostMenuSort event)
	{
		Point mouse = client.getMouseCanvasPosition();
		if (running && !creatures.isEmpty() && !infoWindow.covers(mouse.getX(), mouse.getY()))
		{
			creatureMenu.addEntries(creatures, selected, config.leftClickInfo(),
				creature -> select(creature == selected ? null : creature));
		}
	}

	/** Shows the info of this creature, or of none. */
	void select(RoamingCreature creature)
	{
		selected = creature;
		infoWindow.setPicture(creature == null || creature.getRenderer() == null ? null
			: CreaturePortrait.draw(creature.getRenderer().getModel(), creature.getSpecies().getKind(),
				InfoWindow.PICTURE_WIDTH, InfoWindow.PICTURE_HEIGHT));
		updateInfo();
	}

	/** The info stays up to date while its creature is in view, and closes when it leaves. */
	private void updateInfo()
	{
		if (selected != null && selected.getTier() != CreatureTier.SCENE)
		{
			selected = null;
		}
		if (selected == null)
		{
			infoWindow.hide();
		}
		else
		{
			infoWindow.show(selected.getName(),
				Biography.of(selected, placeNames, System.currentTimeMillis()));
		}
	}

	/**
	 * Moves a creature that has stopped getting anywhere. One in view somewhere it could not have
	 * walked to is put right at once; otherwise the cheap fixes come first (spin, back out, re-plan)
	 * and only then is it carried to the nearest walkable tile, with a fresh start elsewhere as the
	 * last resort.
	 *
	 * @return the off-screen plans left this tick
	 */
	private int rescueIfStuck(RoamingCreature creature, int tick, int plansLeft)
	{
		if (creature.inTransition())
		{
			return plansLeft;
		}
		WorldPoint at = creature.currentTile();
		boolean onOrigin = transportNetwork.hasOrigin(at.getX(), at.getY());

		if (creature.getTier() != CreatureTier.FAR && !onOrigin
			&& !collisionMap.isKnownWalkable(at.getX(), at.getY(), at.getPlane()))
		{
			WorldPoint safe = planner.snapToMesh(at);
			if (!safe.equals(at))
			{
				log.debug("Creature {} was on unwalkable ground at {}; moved to {}", creature.getId(), at, safe);
				creature.relocate(safe);
				creature.noteUnstuck(tick);
				return plansLeft;
			}
		}

		// One partway along an off-screen leg is between planned tiles, not trapped.
		boolean trapped = !onOrigin && (creature.getTier() != CreatureTier.FAR || creature.needsFarPlan(tick))
			&& isTrapped(at);
		if (!trapped && !creature.isStuck(tick))
		{
			return plansLeft;
		}
		if (creature.getTier() == CreatureTier.FAR)
		{
			if (plansLeft <= 0)
			{
				return plansLeft;
			}
			plansLeft--;
		}
		if (!trapped && creature.workFree(roamContext, planner))
		{
			return plansLeft;
		}

		WorldPoint safe = planner.snapToMesh(at);
		if (safe.equals(at) || isTrapped(safe))
		{
			// The map says it is fine here, so it is stuck for a reason the map cannot see.
			census.recount(creatures);
			safe = planner.pickScatterTile(at, census, random);
		}
		log.debug("Rescuing stuck creature {} from {} to {}", creature.getId(), at, safe);
		creature.relocate(safe);
		creature.noteUnstuck(tick);
		return plansLeft;
	}

	private boolean isTrapped(WorldPoint at)
	{
		return worldMesh.isSealedPocket(at.getX(), at.getY(), at.getPlane())
			|| worldMesh.isWater(at.getX(), at.getY(), at.getPlane());
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		if (!running || creatures.isEmpty() || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		int cycle = client.getGameCycle();
		int elapsed = lastGameCycle < 0 ? 0 : cycle - lastGameCycle;
		lastGameCycle = cycle;
		if (elapsed < 0 || elapsed > MOST_ELAPSED_CYCLES)
		{
			elapsed = 0;
		}

		WorldView view = client.getTopLevelWorldView();
		boolean inWorld = view != null && !view.isInstance();
		WorldPoint player = playerTile();
		int tick = client.getTickCount();
		roamContext.setTick(tick);
		roamContext.setSearchBudget(SEARCH_BUDGET_PER_FRAME);

		occupancy.clear();
		for (RoamingCreature creature : creatures)
		{
			occupancy.addTo(RoamContext.tileKey(
				creature.getFineX() / RoamingCreature.TILE,
				creature.getFineY() / RoamingCreature.TILE,
				creature.getPlane()), 1L);
		}

		for (RoamingCreature creature : creatures)
		{
			if (creature.getTier() == CreatureTier.FAR)
			{
				creature.catchUpFar(tick);
			}
			CreatureTier tier = inWorld ? tierOf(creature, view, player) : CreatureTier.FAR;
			creature.setTier(tier, roamContext, planner);
			if (tier != CreatureTier.FAR && elapsed > 0)
			{
				creature.advanceLocal(elapsed, roamContext);
			}
			if (tier == CreatureTier.SCENE)
			{
				ensureRenderer(creature);
			}
			else
			{
				detachRenderer(creature);
			}
		}
	}

	private static CreatureTier tierOf(RoamingCreature creature, WorldView view, WorldPoint player)
	{
		int localX = creature.getFineX() - view.getBaseX() * RoamingCreature.TILE;
		int localY = creature.getFineY() - view.getBaseY() * RoamingCreature.TILE;
		if (view.getPlane() == creature.getPlane() && RoamingCreature.isInScene(view, localX, localY))
		{
			return CreatureTier.SCENE;
		}
		if (player != null && WorldLayout.span(
			creature.getFineX() / RoamingCreature.TILE - player.getX(),
			creature.getFineY() / RoamingCreature.TILE - player.getY()) <= NEAR_DISTANCE_TILES)
		{
			return CreatureTier.NEAR;
		}
		return CreatureTier.FAR;
	}

	/** The player's place in the world, or null where they have none: aboard a boat, or in an instance. */
	private WorldPoint playerTile()
	{
		Player player = client.getLocalPlayer();
		WorldView view = client.getTopLevelWorldView();
		if (player == null || view == null || view.isInstance() || player.getWorldView() != view)
		{
			return null;
		}
		return player.getWorldLocation();
	}

	private void ensureRenderer(RoamingCreature creature)
	{
		if (creature.getRenderer() != null)
		{
			return;
		}
		Model model = modelFactory.modelFor(creature.getSpecies());
		if (model == null)
		{
			return;
		}
		FakeCreature renderer = new FakeCreature(client, creature, model, modelFactory);
		creature.setRenderer(renderer);
		client.registerRuneLiteObject(renderer);
	}

	private void detachRenderer(RoamingCreature creature)
	{
		FakeCreature renderer = creature.getRenderer();
		if (renderer != null)
		{
			client.removeRuneLiteObject(renderer);
			creature.setRenderer(null);
		}
	}

	private void detachAllRenderers()
	{
		for (RoamingCreature creature : creatures)
		{
			detachRenderer(creature);
		}
	}

	private int maximum(Kind kind)
	{
		switch (kind)
		{
			case BUTTERFLY:
				return config.maximumButterflies();
			case LETVEK:
				return config.maximumLetveks();
			case TOY:
				return config.maximumToys();
			default:
				return config.maximumLizards();
		}
	}

	/** Has the oldest of a kind leave until there is room for one more. Other kinds are not affected. */
	private void makeRoom(Kind kind, int most)
	{
		int over = 1 - most;
		for (RoamingCreature creature : creatures)
		{
			over += creature.getSpecies().getKind() == kind ? 1 : 0;
		}
		for (Iterator<RoamingCreature> oldest = creatures.iterator(); over > 0 && oldest.hasNext(); )
		{
			RoamingCreature creature = oldest.next();
			if (creature.getSpecies().getKind() == kind)
			{
				oldest.remove();
				detachRenderer(creature);
				if (creature == selected)
				{
					select(null);
				}
				over--;
				log.debug("The oldest, {} {}, left to make room", creature.getSpecies(), creature.getId());
			}
		}
	}

	private String pickName()
	{
		Set<String> taken = new HashSet<>();
		for (RoamingCreature creature : creatures)
		{
			taken.add(creature.getName());
		}
		return creatureNames.pick(random, taken);
	}

	private void loadAccount()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		String current = configManager.getRSProfileKey();
		if (current == null || current.equals(account))
		{
			return;
		}
		saveCreatures();
		clearCreatures();
		account = current;

		String saved = configManager.getConfiguration(BeFreeConfig.GROUP, account, BeFreeConfig.CREATURES_KEY);
		for (CreatureStore.SavedCreature one : store.deserialise(saved))
		{
			RoamingCreature creature = store.revive(one);
			if (creature == null)
			{
				unknownCreatures.add(one);
				continue;
			}
			creature.relocate(planner.snapToMesh(creature.currentTile()));
			creatures.add(creature);
		}
		// Those saved before there were names. After the rest, so that none takes another's.
		for (RoamingCreature creature : creatures)
		{
			if (creature.getName() == null)
			{
				creature.setName(pickName());
				saveAt = client.getTickCount() + SAVE_SOON_TICKS;
			}
		}
		census.recount(creatures);
		log.debug("Loaded {} creatures, and {} of a kind this version does not know",
			creatures.size(), unknownCreatures.size());
	}

	private void saveCreatures()
	{
		saveAt = -1;
		ticksSinceSave = 0;
		if (account == null || (creatures.isEmpty() && unknownCreatures.isEmpty()))
		{
			return;
		}
		configManager.setConfiguration(BeFreeConfig.GROUP, account, BeFreeConfig.CREATURES_KEY,
			store.serialise(creatures, unknownCreatures));
	}

	private void clearCreatures()
	{
		select(null);
		detachAllRenderers();
		creatures.clear();
		unknownCreatures.clear();
		census.clear();
		account = null;
	}
}
