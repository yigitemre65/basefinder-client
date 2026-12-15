package com.emre.basefinder.modules;

import com.emre.basefinder.module.Category;
import com.emre.basefinder.module.Module;
import com.emre.basefinder.setting.BooleanSetting;
import com.emre.basefinder.setting.IntSetting;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Büyük farmların yanında FPS'i toparlar: farmın ürettiği ama oyuncunun görmesi gerekmeyen şeyleri çizmez ve
 * aynı sesin üst üste çalınmasını keser. Hiçbir şey sunucuya gitmez; sadece bu oyuncunun ekranı ve kulaklığı değişir.
 *
 * Asıl iş mixin'lerde yapılır (varlıklar, parçacıklar, sesler, piston animasyonu, chunk mesh'i); onlar buradaki statik
 * metotlara sorar. Blok sorgusu chunk derleme thread'lerinden geldiği için o durum volatile tutulur.
 */
public class FarmOptimizerModule extends Module {
	/** Aynı sesin tekrarları bu pencere içinde sayılır. */
	private static final long SOUND_WINDOW_MS = 1000L;
	/** Ses sayaçları bu kadar farklı sesi geçerse temizlenir: uzun oturumda sınırsız büyümesin. */
	private static final int MAX_TRACKED_SOUNDS = 256;

	private static FarmOptimizerModule instance;
	private static volatile boolean hideDust;
	private static volatile boolean hideComponents;

	private static final Object2IntMap<Identifier> SOUND_COUNTS = new Object2IntOpenHashMap<>();
	private static long soundWindowStart;

	private final BooleanSetting items = addSetting(new BooleanSetting("items", "Yerdeki eşyaları gizle", true));
	private final BooleanSetting xpOrbs = addSetting(new BooleanSetting("xporbs", "XP kürelerini gizle", true));
	private final BooleanSetting fallingBlocks = addSetting(new BooleanSetting("fallingblocks", "Düşen blokları gizle", true));
	private final BooleanSetting tnt = addSetting(new BooleanSetting("tnt", "Yanan TNT'yi gizle", true));
	private final BooleanSetting explosions = addSetting(new BooleanSetting("explosions", "Patlama parçacıklarını gizle", true));
	private final BooleanSetting soundFilter = addSetting(new BooleanSetting("soundfilter", "Tekrarlayan sesleri kes", true));
	private final IntSetting soundRepeats = addSetting(new IntSetting("soundrepeats", "Saniyede izin verilen tekrar", 4, 1, 10, 1));
	private final BooleanSetting pistons = addSetting(new BooleanSetting("pistons", "Piston animasyonunu gizle", true));
	private final BooleanSetting dust = addSetting(new BooleanSetting("dust", "Kızıltaş tozunu gizle", false));
	private final BooleanSetting components = addSetting(new BooleanSetting("components", "Tekrarlayıcı, karşılaştırıcı, meşale, şalter gizle", false));

	/** Blok gizleme ayarlarının en son uygulanan hali; değişince chunk'lar yeniden derlenir. */
	private int appliedBlockSettings;

	public FarmOptimizerModule() {
		super("farmoptimizer", "Farm Optimizer", "Farmların yanında FPS için eşya, XP, TNT, piston ve kızıltaşı çizmez; tekrarlayan sesleri keser",
				Category.RENDER, InputConstants.UNKNOWN.getValue());
		instance = this;
	}

	private static FarmOptimizerModule active() {
		FarmOptimizerModule module = instance;
		return module != null && module.isEnabled() ? module : null;
	}

	/** Bu varlık çizilmesin mi? */
	public static boolean hidesEntity(Entity entity) {
		FarmOptimizerModule module = active();
		if (module == null) {
			return false;
		}
		return entity instanceof ItemEntity && module.items.get()
				|| entity instanceof ExperienceOrb && module.xpOrbs.get()
				|| entity instanceof FallingBlockEntity && module.fallingBlocks.get()
				|| entity instanceof PrimedTnt && module.tnt.get();
	}

	/** Bu parçacık hiç oluşturulmasın mı? */
	public static boolean hidesParticle(ParticleOptions options) {
		FarmOptimizerModule module = active();
		if (module == null || !module.explosions.get()) {
			return false;
		}
		ParticleType<?> type = options.getType();
		return type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER;
	}

	/** Hareket halindeki piston blokları çizilmesin mi? Blok hareketi bitince yerinde görünür. */
	public static boolean hidesPistons() {
		FarmOptimizerModule module = active();
		return module != null && module.pistons.get();
	}

	/** Chunk mesh'i derlenirken bu blok atlansın mı? Sadece tam blok olmayan kızıltaş parçaları: arkası zaten görünür. */
	public static boolean hidesBlock(BlockState state) {
		if (hideDust && state.is(Blocks.REDSTONE_WIRE)) {
			return true;
		}
		return hideComponents && (state.getBlock() instanceof DiodeBlock || state.getBlock() instanceof RedstoneTorchBlock
				|| state.getBlock() instanceof LeverBlock);
	}

	/**
	 * Bu ses kesilsin mi? Aynı ses bir saniyelik pencerede izin verilen sayıdan fazla çalındıysa fazlası kesilir.
	 * Sadece dünya sesleri sayılır; arayüz, müzik ve oyuncu sesleri hiç kesilmez.
	 */
	public static synchronized boolean mutes(SoundInstance sound) {
		FarmOptimizerModule module = active();
		if (module == null || !module.soundFilter.get() || !isWorldSound(sound.getSource())) {
			return false;
		}
		long now = System.currentTimeMillis();
		if (now - soundWindowStart > SOUND_WINDOW_MS || SOUND_COUNTS.size() > MAX_TRACKED_SOUNDS) {
			soundWindowStart = now;
			SOUND_COUNTS.clear();
		}
		int count = SOUND_COUNTS.getInt(sound.getIdentifier()) + 1;
		SOUND_COUNTS.put(sound.getIdentifier(), count);
		return count > module.soundRepeats.get();
	}

	private static boolean isWorldSound(SoundSource source) {
		return source == SoundSource.BLOCKS || source == SoundSource.NEUTRAL || source == SoundSource.HOSTILE || source == SoundSource.AMBIENT;
	}

	@Override
	protected void onEnable() {
		applyBlockSettings();
	}

	@Override
	protected void onDisable() {
		applyBlockSettings();
	}

	@Override
	public void onTick(Minecraft mc) {
		applyBlockSettings();
	}

	/** Gizlenecek blok türleri değiştiyse chunk mesh'lerini baştan derletir (mesh'ler önbelleklenir). */
	private void applyBlockSettings() {
		boolean wantDust = isEnabled() && dust.get();
		boolean wantComponents = isEnabled() && components.get();
		int settings = (wantDust ? 1 : 0) | (wantComponents ? 2 : 0);
		if (settings == appliedBlockSettings) {
			return;
		}
		appliedBlockSettings = settings;
		hideDust = wantDust;
		hideComponents = wantComponents;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			mc.levelExtractor.allChanged();
		}
	}
}
