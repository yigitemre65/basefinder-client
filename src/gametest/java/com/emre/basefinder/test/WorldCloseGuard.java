package com.emre.basefinder.test;

import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;

/**
 * Fabric'in test aracındaki bir kilitlenmeyi çözer: dünya kapanırken oyun, sunucunun kapatma işini yapmasını bekler
 * (IntegratedServer.halt). Sunucu o tick'in işlerini çoktan bitirdiyse oyunun bir sonraki aşamaya gelmesini bekler ve ikisi
 * de sonsuza kadar durur. Bu durumda oyunun test aracındaki payı (aşamaya varmak, testin işlerini yapmak) onun yerine
 * yürütülür; sunucu sıradaki tick'te kapatma işini yapar ve oyun kendi yoluna döner.
 */
final class WorldCloseGuard {
	private static final long CHECK_MILLIS = 500;
	private static final long STEP_MILLIS = 20;

	private WorldCloseGuard() {
	}

	static void start(Thread client) {
		Thread guard = new Thread(() -> {
			try {
				while (true) {
					Thread.sleep(CHECK_MILLIS);
					// Kısa beklemeler normaldir; aynı yerde iki kontrol üst üste ilerlemiyorsa kilitlenmiştir
					int phase = ThreadingImpl.PHASER.getPhase();
					if (closing(client)) {
						Thread.sleep(CHECK_MILLIS);
						if (closing(client) && ThreadingImpl.PHASER.getPhase() == phase) {
							System.out.println("[test] dunya kapanisi kilitlendi, oyunun yerine ilerletiliyor");
							release(client);
							System.out.println("[test] kilit cozuldu");
						}
					}
				}
			} catch (InterruptedException e) {
				// Test bitti
			}
		}, "Test kapanış koruması");
		guard.setDaemon(true);
		guard.start();
	}

	private static void release(Thread client) throws InterruptedException {
		while (closing(client)) {
			if (ThreadingImpl.CLIENT_SEMAPHORE.tryAcquire()) {
				// Test, oyunda çalışacak bir iş verdi; boş iş testin bu tick'i bitirdiğini söyler
				Runnable task = ThreadingImpl.taskToRun;
				if (task != null) {
					task.run();
				}
			} else if (ThreadingImpl.PHASER.getUnarrivedParties() == 1) {
				ThreadingImpl.PHASER.arrive();
			}
			Thread.sleep(STEP_MILLIS);
		}
	}

	private static boolean closing(Thread client) {
		if (client.getState() != Thread.State.WAITING) {
			return false;
		}
		for (StackTraceElement frame : client.getStackTrace()) {
			if (frame.getClassName().equals("net.minecraft.client.server.IntegratedServer") && frame.getMethodName().equals("halt")) {
				return true;
			}
		}
		return false;
	}
}
