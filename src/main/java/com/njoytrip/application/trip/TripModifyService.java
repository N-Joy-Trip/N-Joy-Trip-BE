package com.njoytrip.application.trip;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.provider.TripCreator;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.trip.Trip;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@Transactional
@RequiredArgsConstructor
public class TripModifyService implements TripCreator {
    private final TripRepository tripRepository;

    @Override
    public Trip create(Long memberId, String title, LocalDate startDate, LocalDate endDate) {
        Trip trip = Trip.create(memberId, title, startDate, endDate);
        return tripRepository.save(trip);
    }

    public void update(Long planId, Long memberId, TripUpdateCommand command) {
        Trip trip = findOwnedTrip(planId, memberId);

        String title = command.title();
        LocalDate startDate = command.startDateProvided()
                ? command.startDate()
                : trip.getStartDate();
        LocalDate endDate = command.endDateProvided()
                ? command.endDate()
                : trip.getEndDate();
        trip.update(title, startDate, endDate);

    }

    public void delete(Long planId, Long memberId) {
        Trip trip = findOwnedTrip(planId, memberId);
        tripRepository.delete(trip);
    }

    private Trip findOwnedTrip(Long planId, Long memberId) {
        return tripRepository.findByIdAndMemberId(planId, memberId)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
    }
}
