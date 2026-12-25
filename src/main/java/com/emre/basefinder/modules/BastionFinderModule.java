package com.emre.basefinder.modules;

import com.emre.basefinder.BaseFinderClient;
import com.emre.basefinder.i18n.Lang;
import com.emre.basefinder.bastion.BastionMemory;
import com.emre.basefinder.bastion.BastionScanner;
import com.emre.basefinder.gui.SiteMapScreen;
import org.jspecify.annotations.Nullable;
import com.emre.basefinder.bastion.BastionSites;
import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.render.EspDraw;
import com.emre.basefinder.render.HudList;
import com.emre.basefinder.render.Toasts;
import com.emre.basefinder.scan.ChunkScanQueue;
import com.emre.basefinder.scan.ChunkTracker;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.ColorSetting;
import com.emre.basefinder.setting.IntSetting;
import com.emre.basefinder.util.AlertSounds;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Bastion Bulucu (yalnızca Nether). Yüklü chunk'lardaki cilalı karataş tuğla yığınlarından bastionları bulur,
 * çevresine çerçeve çizer, içindeki sandıkları ayrı renkte belirgin kutularla işaretler. Dünyaya yazı çizilmez; sandık durumu sol paneldedir.
 * Bulunan bastionlar {@link BastionMemory} ile dünya başına kaydedilir: bir bastion tekrar yüklenince "eski"
 * (daha önce bulunmuş, ne zaman) ya da "yeni" (ilk kez görülüyor) olduğu bildirilir ve sol panelde yazar.
 */
public class BastionFinderModule extends Module implements ChunkTracker.Listener {
	private static final String TITLE = "Bastion Bulucu";
	private static final int RESCAN_INTERVAL_TICKS = 100;
	private static final int REFRESH_INTERVAL_TICKS = 20;
	/** Haberi verilmiş bastionun merkezi yeni kümeye bu kadar yakınsa (yatay) aynı bastion sayılır, tekrar haber verilmez. */
	private static final int SAME_BASTION_DISTANCE = BastionMemory.SAME_BASTION_DISTANCE;
	private static final int COLOR_NEW = 0xFFFDE047;
	private static final int COLOR_OLD = 0xFFB8B8C8;
	private static final int MAX_CHESTS_PER_FRAME = 120;
	private static final int COLOR_BASTION = 0xFFF59E0B;
	/** Nether'ın kırmızı-turuncu tonlarında ve bastion çerçevesinin yanında kaybolmayan renk. */
	private static final int COLOR_CHEST = 0xFF22D3EE;
	private static final int COLOR_HAS_CHEST = 0xFF4ADE80;
	private static final int COLOR_NO_CHEST = 0xFFB8B8C8;
	private static final float FRAME_WIDTH = 2.0F;
	private static final float CHEST_WIDTH = 3.0F;
	private static final int CHEST_FILL_ALPHA = 0x70;
	private static final int HUD_LEFT = 4;
	/** Sol kenarda, Base Finder listesinin altı. */
	private static final int HUD_TOP = 150;

	/** Yüklü bastion sayısı; HUD ve testler okur. */
	private static int loadedCount;
	/** Son haberi verilen bastion eski miydi (testler okur): null = henüz yok. */
	private static @Nullable Boolean lastAnnouncedOld;

	/**
	 * Bu oturumda görülmüş bastion: merkez ve oturumdaki ilk görülmede hafızadaki ilk bulunma zamanı
	 * (0 = hafızada yoktu, yani yeni bastion).
	 */
	private record Seen(int x, int z, long knownSince) {
		boolean isOld() {
			return knownSince > 0;
		}
	}

	private final BooleanSetting frame = addSetting(new BooleanSetting("frame", "Bastion çerçevesi", true));
	private final BooleanSetting chests = addSetting(new BooleanSetting("chests", "Sandıkları işaretle", true));
	private final BooleanSetting notify = addSetting(new BooleanSetting("notify", "Yeni bastionda haber ver", true));
	private final BooleanSetting hud = addSetting(new BooleanSetting("hud", "HUD paneli", true));
	private final BooleanSetting remember = addSetting(new BooleanSetting("remember", "Bastionları hafızaya kaydet", true));
	private final IntSetting range = addSetting(new IntSetting("range", "Sandık menzili", 128, 32, 512, 32));
	private final ColorSetting bastionColor = addSetting(new ColorSetting("color", "Bastion rengi", COLOR_BASTION));
	private final ColorSetting chestColor = addSetting(new ColorSetting("chestcolor", "Sandık rengi", COLOR_CHEST));

	private final ChunkScanQueue queue;
	private final Long2ObjectMap<BastionScanner.ChunkSummary> summaries = new Long2ObjectOpenHashMap<>();
	private List<BastionSites.Cluster> clusters = List.of();
	/** Bu oturumda haberi verilmiş bastionlar: bildirim tekrarlanmasın, panel eski / yeni yazabilsin. */
	private final List<Seen> announced = new ArrayList<>();
	private final BastionMemory memory = new BastionMemory();

	private boolean inNether;
	private boolean summariesChanged;
	private int ticksSinceRefresh;
	private BastionSites.Cluster nearest;
	private String lastLogged = "";
	private List<HudList.Line> hudLines = List.of();

	public BastionFinderModule(ChunkTracker tracker) {
		super("bastion", "Bastion Bulucu", "Nether'da yüklü bastionları bulur, sandıklarını belirgin renkte gösterir",
				Category.FINDER, InputConstants.UNKNOWN.getValue());
		this.queue = new ChunkScanQueue(tracker, RESCAN_INTERVAL_TICKS);
		tracker.addListener(this);
	}

	public static int loadedCount() {
		return loadedCount;
	}

	public static @Nullable Boolean lastAnnouncedOld() {
		return lastAnnouncedOld;
	}

	@Override
	public void onChunkLoad(long chunkKey) {
		if (isEnabled() && inNether) {
			queue.enqueue(chunkKey);
		}
	}

	@Override
	public void onBlockChange(long chunkKey, BlockState oldState, BlockState newState) {
		// Sandık kırılınca ya da konunca kutular hemen güncellensin
		if (isEnabled() && inNether && (oldState.is(Blocks.CHEST) || newState.is(Blocks.CHEST))) {
			queue.enqueueUrgent(chunkKey);
		}
	}

	@Override
	public void onChunkUnload(long chunkKey) {
		if (summaries.remove(chunkKey) != null) {
			summariesChanged = true;
		}
	}

	@Override
	public void onLevelChange() {
		reset();
		announced.clear();
		memory.close();
	}

	@Override
	protected void onDisable() {
		reset();
		memory.save();
	}

	private void reset() {
		summaries.clear();
		queue.clear();
		clusters = List.of();
		nearest = null;
		loadedCount = 0;
		hudLines = List.of();
		// Boyut bir sonraki tick'te yeniden belirlenir; Nether'daysa tarama baştan başlar
		inNether = false;
	}

	@Override
	public void onTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (level == null || player == null) {
			return;
		}
		boolean nether = level.dimension() == Level.NETHER;
		if (nether != inNether) {
			reset();
			inNether = nether;
			if (nether) {
				queue.enqueueAll();
			}
		}
		if (!inNether) {
			hudLines = List.of();
			return;
		}
		if (remember.get()) {
			memory.open(mc, level);
			memory.saveIfDue();
		}

		queue.tick((key, chunk) -> {
			BastionScanner.ChunkSummary summary = BastionScanner.scan(chunk);
			if (summary == null) {
				if (summaries.remove(key) != null) {
					summariesChanged = true;
				}
			} else {
				summaries.put(key, summary);
				summariesChanged = true;
			}
		});

		if (++ticksSinceRefresh >= REFRESH_INTERVAL_TICKS) {
			ticksSinceRefresh = 0;
			refresh(player);
		}
	}

	private void refresh(LocalPlayer player) {
		if (summariesChanged) {
			summariesChanged = false;
			clusters = BastionSites.cluster(summaries);
			loadedCount = clusters.size();
			announceNew(player);
		}

		BastionSites.Cluster closest = null;
		double closestDistance = Double.MAX_VALUE;
		for (BastionSites.Cluster cluster : clusters) {
			double distance = horizontalDistanceSqr(cluster, player);
			if (distance < closestDistance) {
				closestDistance = distance;
				closest = cluster;
			}
		}
		nearest = closest;
		logNearest();
		hudLines = hud.get() ? buildHudLines() : List.of();
	}

	/** Teşhis: en yakın bastionun sandık sayısı ya da yüklü chunk sayısı değişince sandıkların kaynakları yazılır. */
	private void logNearest() {
		if (nearest == null) {
			return;
		}
		String state = nearest.centerX() + " " + nearest.centerZ() + " " + nearest.chests().size() + " " + nearest.chunks();
		if (state.equals(lastLogged)) {
			return;
		}
		lastLogged = state;
		BastionScanner.ChestSources sources = nearest.sources();
		BaseFinderClient.LOGGER.info("[Bastion Bulucu] {} {}: {} sandık ({} chunk, {} tuğla; blok varlığıyla {}, varlıksız blok {}, gizli {}, hafızada {}; paketteki tüm blok varlıkları {})",
				nearest.centerX(), nearest.centerZ(), nearest.chests().size(), nearest.chunks(), nearest.bricks(),
				sources.entity(), sources.block(), sources.hidden(), sources.remembered(), sources.packetEntities());
	}

	private void announceNew(LocalPlayer player) {
		BastionSites.Cluster firstNew = null;
		Seen firstSeen = null;
		int newCount = 0;
		boolean recording = remember.get() && memory.isOpen();
		for (BastionSites.Cluster cluster : clusters) {
			// Hafızaya her güncellemede yazılır (son görülme, en çok sandık); dönen eski kayıt "daha önce bulunmuş" demektir
			BastionMemory.Entry previous = recording
					? memory.remember(cluster.centerX(), cluster.centerY(), cluster.centerZ(), cluster.chests().size())
					: null;
			if (findSeen(cluster) != null) {
				continue;
			}
			Seen seen = new Seen(cluster.centerX(), cluster.centerZ(), previous == null ? 0L : previous.firstSeen());
			announced.add(seen);
			lastAnnouncedOld = seen.isOld();
			BaseFinderClient.LOGGER.info("[Bastion Bulucu] {} bastion: {} {} ({} sandık{})", seen.isOld() ? "eski" : "yeni",
					cluster.centerX(), cluster.centerZ(), cluster.chests().size(),
					seen.isOld() ? "; ilk bulunma " + SiteMapScreen.ago(System.currentTimeMillis() - seen.knownSince()) : "");
			if (firstNew == null) {
				firstNew = cluster;
				firstSeen = seen;
			}
			newCount++;
		}
		if (firstNew != null && notify.get()) {
			String others = newCount > 1 ? " §7(+" + (newCount - 1) + ")" : "";
			String age = !recording ? "Bastion"
					: firstSeen.isOld() ? Lang.t("Eski bastion") + " §7(" + SiteMapScreen.ago(System.currentTimeMillis() - firstSeen.knownSince()) + ")§r"
					: "§a" + Lang.t("Yeni bastion") + "§r";
			Toasts.show(TITLE, age + ": §e" + firstNew.centerX() + " " + firstNew.centerZ() + "§r, " + Lang.count(firstNew.chests().size(), " sandık") + others,
					bastionColor.get());
			AlertSounds.play(firstSeen.isOld() ? AlertSounds.Alert.OLD_BASTION : AlertSounds.Alert.BASTION);
		}
	}

	private @Nullable Seen findSeen(BastionSites.Cluster cluster) {
		long limit = (long) SAME_BASTION_DISTANCE * SAME_BASTION_DISTANCE;
		for (Seen seen : announced) {
			long dx = seen.x() - cluster.centerX();
			long dz = seen.z() - cluster.centerZ();
			if (dx * dx + dz * dz <= limit) {
				return seen;
			}
		}
		return null;
	}

	/** Sol panel yalnızca en yakın bastionda sandık olup olmadığını söyler; yakında bastion yoksa panel hiç çizilmez. */
	private List<HudList.Line> buildHudLines() {
		if (nearest == null) {
			return List.of();
		}
		int chestCount = nearest.chests().size();
		HudList.Line chestLine = chestCount > 0
				? new HudList.Line(Lang.t("Bastion: Sandık var (") + chestCount + ")", COLOR_HAS_CHEST)
				: new HudList.Line(Lang.t("Bastion: Sandık yok"), COLOR_NO_CHEST);
		Seen seen = remember.get() && memory.isOpen() ? findSeen(nearest) : null;
		if (seen == null) {
			return List.of(chestLine);
		}
		HudList.Line ageLine = seen.isOld()
				? new HudList.Line(Lang.t("Eski bastion") + " (" + SiteMapScreen.ago(System.currentTimeMillis() - seen.knownSince()) + ")", COLOR_OLD)
				: new HudList.Line(Lang.t("Yeni bastion"), COLOR_NEW);
		return List.of(chestLine, ageLine);
	}

	@Override
	public void onWorldRender(LevelExtractionContext context) {
		if (!inNether) {
			return;
		}
		Vec3 cameraPos = context.camera().position();
		// Dünyada yazı ve yön çizgisi yok (kullanıcı istemedi): bilgi sol paneldedir, burada yalnızca çerçeve ve kutular
		if (frame.get()) {
			for (BastionSites.Cluster cluster : clusters) {
				EspDraw.frame(cluster.box(), bastionColor.get(), FRAME_WIDTH, cameraPos);
			}
		}
		if (chests.get()) {
			drawChests(cameraPos);
		}
	}

	/**
	 * Sandıklar kalın çizgili, dolgulu ve soluklaşmayan kutuyla, bastion çerçevesinden ayrı renkte çizilir: içeride
	 * ilk bakışta seçilsin. Bastion başına birkaç sandık olduğu için göz yorgunluğu ayarının dışında tutulur.
	 */
	private void drawChests(Vec3 cameraPos) {
		double maxDistanceSqr = (double) range.get() * range.get();
		int color = chestColor.get();
		int drawn = 0;
		for (BastionSites.Cluster cluster : clusters) {
			LongList chestList = cluster.chests();
			for (int i = 0; i < chestList.size(); i++) {
				AABB box = new AABB(BlockPos.of(chestList.getLong(i)));
				if (box.distanceToSqr(cameraPos) > maxDistanceSqr || !EspDraw.highlightBox(box, color, CHEST_WIDTH, CHEST_FILL_ALPHA, cameraPos)) {
					continue;
				}
				if (++drawn >= MAX_CHESTS_PER_FRAME) {
					return;
				}
			}
		}
	}

	@Override
	public void onHud(GuiGraphicsExtractor graphics) {
		if (hud.get()) {
			HudList.draw(graphics, Minecraft.getInstance().font, hudLines, "bastion.list", Lang.t("Bastion Bulucu"), HUD_LEFT, HUD_TOP, false);
		}
	}

	private static double horizontalDistanceSqr(BastionSites.Cluster cluster, LocalPlayer player) {
		double dx = cluster.centerX() + 0.5 - player.getX();
		double dz = cluster.centerZ() + 0.5 - player.getZ();
		return dx * dx + dz * dz;
	}
}
