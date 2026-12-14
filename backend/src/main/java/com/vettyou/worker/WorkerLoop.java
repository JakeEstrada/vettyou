package com.vettyou.worker;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/** How many jobs this process may run at once, and whether it is still accepting new ones. */
@Component
public class WorkerLoop {

	private final int concurrency;

	private final AtomicBoolean open = new AtomicBoolean(true);

	private final AtomicInteger inFlight = new AtomicInteger();

	public WorkerLoop(@Value("${vettyou.process.concurrency:1}") int concurrency) {
		int bounded = Math.max(1, concurrency);
		this.concurrency = Math.min(bounded, 8);
	}

	public boolean accepting() {
		return open.get() && inFlight.get() < concurrency;
	}

	public void begin() {
		inFlight.incrementAndGet();
	}

	public void end() {
		inFlight.updateAndGet(value -> Math.max(0, value - 1));
	}

	public int inFlight() {
		return inFlight.get();
	}

	public int concurrency() {
		return concurrency;
	}

	@PreDestroy
	public void close() {
		open.set(false);
	}

}
