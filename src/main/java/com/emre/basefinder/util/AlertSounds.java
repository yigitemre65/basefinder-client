package com.emre.basefinder.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Modüllerin uyarı sesleri. Her olayın nota bloğu sesleriyle çalınan kendi kısa ezgisi vardır; ezgiler yer bulunca yükselir,
 * tehlikede alçalır ya da iki nota arasında gidip gelir. "Uyarı Sesleri" modülü kapalıyken eski tek sesler çalar.
 *
 * Aynı anda tek ezgi çalar: önemli olan önemsizi keser, diğerleri sırada bekler, kısa sürede yinelenen olay atlanır.
 * Yalnızca oyun thread'inden çağrılır.
 */
public final class AlertSounds {
	private static final int INFO = 0;
	private static final int IMPORTANT = 1;
	private static final int DANGER = 2;

	/** Bir uyarının nasıl çalacağı; ayarda bu sırayla durur. */
	public enum Mode {
		TUNE("Yeni ezgi"), CLASSIC("Varsayılan ses"), OFF("Kapalı");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	/** Ezgi yazımı: "tick:yarımton" çiftleri; yarımton nota bloğundaki tık sayısıdır (0-24). Aynı tick'teki notalar akordur. */
	public enum Alert {
		LARGE_BASE("Büyük base", IMPORTANT, SoundEvents.NOTE_BLOCK_PLING, 0.8F, "0:6 2:10 4:13 6:18 9:13 9:18 9:22", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		BASE("Base", IMPORTANT, SoundEvents.NOTE_BLOCK_PLING, 0.7F, "0:6 2:10 4:13 7:18", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		CAMP("Kamp", INFO, SoundEvents.NOTE_BLOCK_PLING, 0.55F, "0:10 3:13", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		PLACE("Diğer yer", INFO, SoundEvents.NOTE_BLOCK_HARP, 0.6F, "0:13 3:13", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		BASTION("Yeni bastion", IMPORTANT, SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE, 0.8F, "0:6 2:9 4:13 7:18 7:9", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		OLD_BASTION("Eski bastion", INFO, SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE, 0.6F, "0:13 3:9", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 0.6F),
		DEBRIS("Kalıntı", IMPORTANT, SoundEvents.NOTE_BLOCK_BELL, 0.5F, "0:8 2:8 4:15", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.0F),
		SPECIAL_CHUNK("Özel chunk", INFO, SoundEvents.NOTE_BLOCK_CHIME, 0.5F, "0:6 3:13", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.2F),
		SALE("Satış", INFO, SoundEvents.NOTE_BLOCK_BELL, 0.45F, "0:10 1:15", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.4F),
		ARRIVAL("Hedefe varış", INFO, SoundEvents.NOTE_BLOCK_FLUTE, 0.8F, "0:6 3:11 6:15", SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 1.4F),
		RTP_FOUND("Auto RTP buldu", IMPORTANT, SoundEvents.NOTE_BLOCK_BIT, 0.5F, "0:13 2:13 4:13 6:18 9:15 12:18 12:22", SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F),
		RTP_STOPPED("Auto RTP durdu", IMPORTANT, SoundEvents.NOTE_BLOCK_BIT, 0.45F, "0:13 3:10 6:6", SoundEvents.PLAYER_LEVELUP, 1.0F, 0.6F),
		TOTEM_POP("Totem patladı", DANGER, SoundEvents.NOTE_BLOCK_PLING, 1.0F, "0:20 2:15", SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.4F),
		NO_TOTEM("Totem yok", DANGER, SoundEvents.NOTE_BLOCK_PLING, 1.0F, "0:14 2:8 5:14 7:8", SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.7F),
		PLAYER("Oyuncu yakında", DANGER, SoundEvents.NOTE_BLOCK_XYLOPHONE, 0.9F, "0:6 2:12 4:6", SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.6F),
		STAFF("Yetkili", DANGER, SoundEvents.NOTE_BLOCK_BIT, 0.8F, "0:18 2:12 4:18 6:12 8:18 10:12", SoundEvents.ANVIL_LAND, 0.4F, 1.8F),
		TELEPORT_TRAP("Işınlanma tuzağı", DANGER, SoundEvents.NOTE_BLOCK_DIDGERIDOO, 1.0F, "0:12 3:6 6:12 9:6", SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.6F),
		DURABILITY("Eşya kırılıyor", IMPORTANT, SoundEvents.NOTE_BLOCK_GUITAR, 0.8F, "0:15 2:11 4:8", SoundEvents.ITEM_BREAK.value(), 0.7F, 1.0F),
		WEATHER("Hava durumu", INFO, SoundEvents.NOTE_BLOCK_CHIME, 0.5F, "0:10 3:8 6:5", SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, 1.2F);

		private final String label;
		private final int priority;
		private final Holder<SoundEvent> instrument;
		private final float volume;
		private final int[] ticks;
		private final int[] semitones;
		private final SoundEvent classic;
		private final float classicVolume;
		private final float classicPitch;

		Alert(String label, int priority, Holder<SoundEvent> instrument, float volume, String melody, SoundEvent classic, float classicVolume, float classicPitch) {
			this.label = label;
			this.priority = priority;
			this.instrument = instrument;
			this.volume = volume;
			String[] notes = melody.split(" ");
			ticks = new int[notes.length];
			semitones = new int[notes.length];
			for (int i = 0; i < notes.length; i++) {
				int colon = notes[i].indexOf(':');
				ticks[i] = Integer.parseInt(notes[i].substring(0, colon));
				semitones[i] = Integer.parseInt(notes[i].substring(colon + 1));
			}
			this.classic = classic;
			this.classicVolume = classicVolume;
			this.classicPitch = classicPitch;
		}

		public String label() {
			return label;
		}

		/** Nota bloğundaki gibi: 12 tık bir oktav, 12. tık sesin özgün perdesi. */
		private float pitch(int note) {
			return (float) Math.pow(2, (semitones[note] - 12) / 12.0);
		}
	}

	/** Modülün verdiği ayarlar. */
	public interface Config {
		/** 0-1 arası genel ses. */
		float volume();

		Mode mode(Alert alert);
	}

	private static final int MAX_WAITING = 2;
	/** Ezgi bittikten sonra sıradakine geçmeden önceki boşluk. */
	private static final int GAP_TICKS = 4;
	/** Tehlike dışındaki bir olay bu süre içinde yinelenirse yeniden çalmaz. */
	private static final int REPEAT_TICKS = 40;

	private static @Nullable Config config;
	private static @Nullable Alert playing;
	private static int position;
	private static int nextNote;
	private static final List<Alert> WAITING = new ArrayList<>();
	private static final Map<Alert, Long> LAST = new EnumMap<>(Alert.class);
	private static long clock;
	/** Testler için: çalınan nota sayısı. */
	private static int playedNotes;

	private AlertSounds() {
	}

	/** Modül açılınca ayarlarıyla, kapanınca null ile çağrılır. */
	public static void configure(@Nullable Config newConfig) {
		config = newConfig;
		stop();
	}

	private static void stop() {
		playing = null;
		WAITING.clear();
	}

	public static void play(Alert alert) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		if (config == null) {
			playClassic(player, alert, 1F);
			return;
		}
		Mode mode = config.mode(alert);
		if (mode == Mode.CLASSIC) {
			playClassic(player, alert, config.volume());
			return;
		}
		if (mode == Mode.OFF || alert == playing || WAITING.contains(alert)) {
			return;
		}
		Long last = LAST.get(alert);
		if (alert.priority < DANGER && last != null && clock - last < REPEAT_TICKS) {
			return;
		}
		LAST.put(alert, clock);
		if (playing == null || alert.priority > playing.priority) {
			start(alert);
			return;
		}
		int index = 0;
		while (index < WAITING.size() && WAITING.get(index).priority >= alert.priority) {
			index++;
		}
		WAITING.add(index, alert);
		if (WAITING.size() > MAX_WAITING) {
			WAITING.removeLast();
		}
	}

	/** Ayarlardan dinleme: uyarıyı seçili sesiyle hemen çalar, süren ezgiyi keser; uyarı kapalıysa susar. */
	public static void preview(Alert alert) {
		LocalPlayer player = Minecraft.getInstance().player;
		Mode mode = config == null ? Mode.CLASSIC : config.mode(alert);
		stop();
		if (mode == Mode.TUNE) {
			start(alert);
		} else if (mode == Mode.CLASSIC && player != null) {
			playClassic(player, alert, config == null ? 1F : config.volume());
		}
	}

	private static void playClassic(LocalPlayer player, Alert alert, float volume) {
		if (volume > 0) {
			player.playSound(alert.classic, alert.classicVolume * volume, alert.classicPitch);
		}
	}

	private static void start(Alert alert) {
		playing = alert;
		position = 0;
		nextNote = 0;
	}

	/** Modül açıkken her tick çağrılır. */
	public static void tick(Minecraft mc) {
		clock++;
		Alert alert = playing;
		if (alert == null || config == null) {
			return;
		}
		while (nextNote < alert.ticks.length && alert.ticks[nextNote] <= position) {
			float volume = alert.volume * config.volume();
			if (volume > 0) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(alert.instrument.value(), alert.pitch(nextNote), volume));
			}
			playedNotes++;
			nextNote++;
		}
		if (nextNote >= alert.ticks.length && position >= alert.ticks[alert.ticks.length - 1] + GAP_TICKS) {
			playing = null;
			if (!WAITING.isEmpty()) {
				start(WAITING.removeFirst());
			}
			return;
		}
		position++;
	}

	/** Testler için. */
	public static @Nullable Alert playing() {
		return playing;
	}

	/** Testler için. */
	public static List<Alert> waiting() {
		return List.copyOf(WAITING);
	}

	/** Testler için. */
	public static int playedNotes() {
		return playedNotes;
	}

	/** Testler için: çalanı, sırayı ve yineleme kaydını siler. */
	public static void resetForTest() {
		stop();
		LAST.clear();
		playedNotes = 0;
	}
}
