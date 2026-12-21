package com.njoytrip.application.attraction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AttractionRegionTest {

	@Test
	void removesOnlyTheRegionAlreadyUsedAsAFilter() {
		assertThat(AttractionRegion.semanticQuery("속초시에서 비 오는 날 갈 곳", "속초"))
			.isEqualTo("비 오는 날 갈 곳");
		assertThat(AttractionRegion.semanticQuery("서울숲 산책", "서울")).isEqualTo("서울숲 산책");
		assertThat(AttractionRegion.semanticQuery("속초", "속초")).isEqualTo("속초");
		assertThat(AttractionRegion.semanticQuery("공능", null)).isEqualTo("공능");
	}
}
