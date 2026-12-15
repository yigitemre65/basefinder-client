package com.emre.basefinder.enchant;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Oto Büyü'nün yenilemede ürettiği ve öğütme taşında sökülmek üzere envantere aldığı değersiz büyülü kitaplar.
 *
 * Yalnızca buraya kaydedilen kitaplar taşa götürülür: oyuncunun kendi büyülü kitapları (aynı büyüyü taşısalar bile
 * kayıttaki adetten fazlası) hiçbir zaman sökülmez. Kitap envanterde yerine göre değil içeriğine göre (eşya ve
 * bileşenleri) tanınır; aynı içerikli iki kitap birbirinin yerine geçebilir, adet tutulduğu sürece fark etmez.
 */
public final class JunkBooks {
	private final List<ItemStack> books = new ArrayList<>();

	public void add(ItemStack book) {
		books.add(book.copyWithCount(1));
	}

	public int size() {
		return books.size();
	}

	public boolean isEmpty() {
		return books.isEmpty();
	}

	/** Bu yığın kayıtlı bir değersiz kitap mı? */
	public boolean contains(ItemStack stack) {
		for (ItemStack book : books) {
			if (ItemStack.isSameItemSameComponents(book, stack)) {
				return true;
			}
		}
		return false;
	}

	/** Taşa konan kitabı kayıttan düşer. */
	public void consume(ItemStack stack) {
		Iterator<ItemStack> iterator = books.iterator();
		while (iterator.hasNext()) {
			if (ItemStack.isSameItemSameComponents(iterator.next(), stack)) {
				iterator.remove();
				return;
			}
		}
	}

	public void clear() {
		books.clear();
	}
}
