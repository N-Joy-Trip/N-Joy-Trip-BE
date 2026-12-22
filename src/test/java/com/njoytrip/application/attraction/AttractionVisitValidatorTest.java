package com.njoytrip.application.attraction;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.attraction.provider.AttractionVisitValidator;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.VisitAvailability;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class AttractionVisitValidatorTest {

	@Autowired AttractionVisitValidator validator;
	@Autowired EntityManager entityManager;

	@Test
	void rechecksOperatingInfoFromDatabase() {
		var attraction = Attraction.create(null, "박물관", null, null, AttractionType.CULTURAL_FACILITY,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, "09:00~18:00", "연중무휴", null));
		entityManager.persist(attraction);
		entityManager.flush();
		long id = attraction.getId();
		entityManager.clear();

		var monday = LocalDate.of(2026, 12, 21);
		var start = LocalTime.of(10, 0);
		var end = LocalTime.of(11, 0);
		assertThat(validator.validate(id, monday, start, end)).isEqualTo(VisitAvailability.AVAILABLE);

		entityManager.createNativeQuery("update attraction set closed_days = '매주 월요일' where id = :id")
			.setParameter("id", id)
			.executeUpdate();
		entityManager.clear();

		assertThat(validator.validate(id, monday, start, end)).isEqualTo(VisitAvailability.CLOSED_DAY);
	}
}
