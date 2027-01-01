package io.github.dierks27.mouseguard.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ReportWriterTest {
	@Test
	void aHangingDiskHoldsUpNobodyAndIsWrittenDown() throws InterruptedException {
		CountDownLatch disk = new CountDownLatch(1);
		BlockingQueue<String> written = new LinkedBlockingQueue<>();
		ReportWriter writer = new ReportWriter(text -> {
			try {
				disk.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			written.add(text);
		});
		writer.start();
		long start = System.nanoTime();
		for (int i = 0; i < 400; i++) {
			writer.write("line " + i + "\n");
		}
		assertTrue(System.nanoTime() - start < 1_000_000_000L);
		Thread.sleep(2100);
		writer.tellGameLog("a line for the game's log comes last, as after a freeze");
		disk.countDown();
		assertEquals("line 0\n", written.poll(5, TimeUnit.SECONDS));
		String last = "";
		while (!last.contains("could only be written")) {
			last = written.poll(5, TimeUnit.SECONDS);
			assertTrue(last != null);
		}
		assertTrue(last.contains("up to 2."), last);
	}

	@Test
	void linesThatFindNoRoomAreCounted() throws InterruptedException {
		CountDownLatch disk = new CountDownLatch(1);
		BlockingQueue<String> written = new LinkedBlockingQueue<>();
		ReportWriter writer = new ReportWriter(text -> {
			try {
				disk.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			written.add(text);
		});
		for (int i = 0; i < 600; i++) {
			writer.write("line " + i + "\n");
		}
		writer.start();
		Thread.sleep(2100);
		disk.countDown();
		String last = "";
		while (!last.contains("could only be written")) {
			last = written.poll(5, TimeUnit.SECONDS);
			assertTrue(last != null);
		}
		assertTrue(last.contains("lines lost so far: 100"), last);
	}
}
