package org.springframework.samples.petclinic.upstream;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UpstreamClockTests {

	@Test
	void mockClockIsPinned() {
		UpstreamClock clock = new UpstreamClock("2026-11-15T17:00:00Z");
		assertThat(clock.clock().instant()).isEqualTo(Instant.parse("2026-11-15T17:00:00Z"));
	}

	@Test
	void blankMeansTheSystemClock() {
		Instant before = Instant.now();
		Instant now = new UpstreamClock("").clock().instant();
		assertThat(now).isBetween(before, Instant.now());
	}

	@Test
	void todayIsTheDayInTokyo() {
		// Tokyo is on UTC+9 all year, so 14:30 UTC on 15 November is still 15 November
		// there
		assertThat(new UpstreamClock("2026-11-15T14:30:00Z").today()).hasToString("2026-11-15");
		// and 15:30 UTC is already 16 November
		assertThat(new UpstreamClock("2026-11-15T15:30:00Z").today()).hasToString("2026-11-16");
	}

}
