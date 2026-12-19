package com.njoytrip.application.trip;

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
    public Trip create(Long memberId, String title, LocalDate startDate, LocalDate endDate){
        Trip trip = Trip.create(memberId,title,startDate,endDate);
        return tripRepository.save(trip);
    }
}
