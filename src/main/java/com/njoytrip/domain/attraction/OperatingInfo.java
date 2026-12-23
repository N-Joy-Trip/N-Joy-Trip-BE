package com.njoytrip.domain.attraction;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record OperatingInfo(
	@Column(columnDefinition = "TEXT") String phoneNumber,
	@Column(name = "operating_hours", columnDefinition = "TEXT") String operatingHours,
	@Column(columnDefinition = "TEXT") String closedDays,
	Boolean parkingAvailable,
	@Column(columnDefinition = "TEXT") String operatingPeriod,
	@Column(columnDefinition = "TEXT") String reservationGuide,
	@Column(columnDefinition = "TEXT") String usageFee,
	@Column(columnDefinition = "TEXT") String facilities,
	@Column(columnDefinition = "TEXT") String eventStartDate,
	@Column(columnDefinition = "TEXT") String eventEndDate,
	@Column(columnDefinition = "TEXT") String eventPlace
) {
	public OperatingInfo(String phoneNumber, String operatingHours, String closedDays, Boolean parkingAvailable) {
		this(phoneNumber, operatingHours, closedDays, parkingAvailable, null, null, null, null, null, null, null);
	}

	public static VisitAvailability verifyVisit(OperatingInfo info, LocalDate date, LocalTime start, LocalTime end) {
		return OperatingHours.verify(info, date, start, end);
	}

	public static VisitAvailability verifyVisitDay(OperatingInfo info, LocalDate date) {
		return OperatingHours.verifyDay(info, date);
	}

	public OperatingInfo fillMissing(OperatingInfo other) {
		return new OperatingInfo(prefer(phoneNumber, other.phoneNumber), prefer(operatingHours, other.operatingHours),
			prefer(closedDays, other.closedDays), parkingAvailable == null ? other.parkingAvailable : parkingAvailable,
			prefer(operatingPeriod, other.operatingPeriod), prefer(reservationGuide, other.reservationGuide),
			prefer(usageFee, other.usageFee), prefer(facilities, other.facilities),
			prefer(eventStartDate, other.eventStartDate), prefer(eventEndDate, other.eventEndDate),
			prefer(eventPlace, other.eventPlace));
	}

	public OperatingInfo basicInfo() {
		return new OperatingInfo(phoneNumber, operatingHours, closedDays, parkingAvailable);
	}

	public OperatingInfo withDetailsFrom(OperatingInfo other) {
		return new OperatingInfo(phoneNumber, operatingHours, closedDays, parkingAvailable,
			other.operatingPeriod, other.reservationGuide, other.usageFee, other.facilities,
			other.eventStartDate, other.eventEndDate, other.eventPlace);
	}

	private static String prefer(String stored, String external) {
		return stored == null || stored.isBlank() ? external : stored;
	}
}
