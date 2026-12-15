package com.emre.basefinder.market;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * DonutSMP API yanıtlarını çözer (şema: api.donutsmp.net/swagger/doc.json, api.AhResponse ve
 * api.TransactionHistoryResponse). Eksik ya da bozuk alanı olan kayıt atlanır; biri bozuk diye sayfanın tamamı gitmez.
 */
public final class MarketParser {
	/** Bir satış: ilanın kendisi ve satıldığı an (aynı satış iki kez sayılmasın diye). */
	public record Sale(MarketListing listing, long soldAt) {
	}

	private MarketParser() {
	}

	/** /v1/auction/list yanıtı. */
	public static List<MarketListing> listings(String json) {
		List<MarketListing> listings = new ArrayList<>();
		for (JsonObject entry : results(json)) {
			MarketListing listing = listing(entry);
			if (listing != null) {
				listings.add(listing);
			}
		}
		return listings;
	}

	/** /v1/auction/transactions yanıtı. */
	public static List<Sale> sales(String json) {
		List<Sale> sales = new ArrayList<>();
		for (JsonObject entry : results(json)) {
			MarketListing listing = listing(entry);
			if (listing != null) {
				sales.add(new Sale(listing, number(entry, "unixMillisDateSold")));
			}
		}
		return sales;
	}

	private static List<JsonObject> results(String json) {
		List<JsonObject> entries = new ArrayList<>();
		try {
			JsonElement root = JsonParser.parseString(json);
			if (root.isJsonObject() && root.getAsJsonObject().get("result") instanceof JsonArray array) {
				for (JsonElement element : array) {
					if (element.isJsonObject()) {
						entries.add(element.getAsJsonObject());
					}
				}
			}
		} catch (JsonParseException | IllegalStateException ignored) {
			// JSON değil (ör. hata sayfası): boş liste
		}
		return entries;
	}

	private static MarketListing listing(JsonObject entry) {
		if (!(entry.get("item") instanceof JsonObject item)) {
			return null;
		}
		String id = text(item, "id");
		long price = number(entry, "price");
		int count = (int) number(item, "count");
		if (id.isEmpty() || price <= 0 || count <= 0) {
			return null;
		}
		JsonObject seller = entry.get("seller") instanceof JsonObject object ? object : new JsonObject();
		String name = text(item, "display_name");
		boolean container = item.get("contents") instanceof JsonArray contents && !contents.isEmpty();
		return new MarketListing(MarketListing.normalizeId(id), name.isEmpty() ? id : name, count, price,
				text(seller, "name"), text(seller, "uuid"), variant(item), container);
	}

	/** Büyüler (ada göre sıralı) ve zırh süsü tek metinde: aynı büyülere sahip eşyalar aynı anahtarı alsın. */
	private static String variant(JsonObject item) {
		if (!(item.get("enchants") instanceof JsonObject data)) {
			return "";
		}
		Map<String, Long> levels = new TreeMap<>();
		if (data.get("enchantments") instanceof JsonObject enchantments && enchantments.get("levels") instanceof JsonObject map) {
			for (String enchantment : map.keySet()) {
				levels.put(MarketListing.normalizeId(enchantment), number(map, enchantment));
			}
		}
		StringBuilder variant = new StringBuilder();
		levels.forEach((enchantment, level) -> variant.append(variant.isEmpty() ? "" : ",").append(enchantment).append('=').append(level));
		if (data.get("trim") instanceof JsonObject trim) {
			String trimText = text(trim, "pattern") + "/" + text(trim, "material");
			if (trimText.length() > 1) {
				variant.append(variant.isEmpty() ? "" : ",").append("trim=").append(MarketListing.normalizeId(trimText));
			}
		}
		return variant.toString();
	}

	private static String text(JsonObject object, String field) {
		JsonElement element = object.get(field);
		return element != null && element.isJsonPrimitive() ? element.getAsString() : "";
	}

	private static long number(JsonObject object, String field) {
		JsonElement element = object.get(field);
		try {
			return element != null && element.isJsonPrimitive() ? Math.round(element.getAsDouble()) : 0L;
		} catch (NumberFormatException e) {
			return 0L;
		}
	}
}
