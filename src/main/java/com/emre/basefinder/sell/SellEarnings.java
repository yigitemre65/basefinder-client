package com.emre.basefinder.sell;

import com.emre.basefinder.donut.DonutLedger;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Satıştan gelen para: sunucunun "... sold ... for $ 4.4K" / "... sattınız ... $..." mesajlarından okunur.
 *
 * DonutSMP'nin kendi satış mesajının tam biçimi loglarda yok (yalnızca başka oyuncunun "X sold multiple items for $ 4.4K"
 * satırı var); bu yüzden kalıp gevşek tutuldu ve yalnızca bizim satışımızın hemen ardından gelen mesajlar sayılır.
 */
public final class SellEarnings {
	/** Satıştan sonra bu kadar süre içindeki satış mesajları bize ait sayılır. */
	private static final long WINDOW_MS = 6000;
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern AMOUNT = Pattern.compile("\\$ ?([0-9][0-9.,]* ?[KMBT]?)", Pattern.CASE_INSENSITIVE);

	private long windowEndsAt;
	private long sessionTotal;
	private int sessionSales;
	private long lastJobTotal;

	/** Bir satış (menü kapandı, alet vuruldu) yapıldı: sıradaki mesajlar dinlenir. */
	public void expect() {
		windowEndsAt = System.currentTimeMillis() + WINDOW_MS;
	}

	public void startJob() {
		lastJobTotal = 0;
	}

	/** @return mesaj satış geliri olarak sayıldıysa tutarı, yoksa 0 */
	public long accept(String message) {
		if (System.currentTimeMillis() > windowEndsAt) {
			return 0;
		}
		long amount = parse(message);
		if (amount > 0) {
			sessionTotal += amount;
			sessionSales++;
			lastJobTotal += amount;
		}
		return amount;
	}

	public static long parse(String message) {
		String plain = FORMATTING.matcher(message).replaceAll("");
		String lower = plain.toLowerCase(Locale.ROOT);
		if (!lower.contains("sold") && !lower.contains("satt")) {
			return 0;
		}
		Matcher matcher = AMOUNT.matcher(plain);
		return matcher.find() ? DonutLedger.parseMoney(matcher.group(1)) : 0;
	}

	public long sessionTotal() {
		return sessionTotal;
	}

	public int sessionSales() {
		return sessionSales;
	}

	public long lastJobTotal() {
		return lastJobTotal;
	}
}
