package com.njoytrip.application.trip;

import com.njoytrip.application.attraction.AttractionErrorCode;
import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.trip.required.TripPlaceRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
@RequiredArgsConstructor
public class TripPlaceModifyService {
    private final TripRepository tripRepository;
    private final TripPlaceRepository tripPlaceRepository;
    private final AttractionFinder attractionFinder;

    public TripPlace addPlace(Long planId, Long memberId, Long attractionId) {
        Trip trip = lockOwnedTrip(planId, memberId);
        Attraction attraction = attractionFinder.findById(attractionId);
        if (!attraction.getType().isSupported()) {
            throw new BusinessException(AttractionErrorCode.ATTRACTION_TYPE_UNSUPPORTED);
        }
        int nextOrder = tripPlaceRepository
                .findMaxVisitOrderByTripIdAndVisitDateIsNull(planId) + 1;

        TripPlace tripPlace = TripPlace.create(trip, attraction, nextOrder);
        TripPlace saved = tripPlaceRepository.save(tripPlace);
        trip.increaseRevision();
        return saved;
    }

    public void deletePlace(Long planId, Long memberId, Long placeId) {
        Trip trip = lockOwnedTrip(planId, memberId);
        TripPlace place = findPlace(planId, placeId);
        List<TripPlace> group = loadGroup(planId, place.getVisitDate());
        group.remove(place);
        tripPlaceRepository.delete(place);
        renumber(group, place.getVisitDate());
        trip.increaseRevision();
    }

    public void movePlace(Long planId, Long memberId, Long placeId, LocalDate visitDate, Long beforePlaceId) {
        Trip trip = lockOwnedTrip(planId, memberId);
        TripPlace place = findPlace(planId, placeId);
        LocalDate originalDate = place.getVisitDate();
        List<TripPlace> source = loadGroup(planId, originalDate);
        source.remove(place);
        boolean sameGroup = Objects.equals(originalDate, visitDate);
        List<TripPlace> target = sameGroup ? source : loadGroup(planId, visitDate);
        int position = target.size();
        if (beforePlaceId != null) {
            position = target.indexOf(findPlace(planId, beforePlaceId));
            if (position < 0) {
                throw new BusinessException(TripErrorCode.INVALID_PLACE_POSITION);
            }
        }
        target.add(position, place);
        boolean changed = renumber(target, visitDate);
        if (!sameGroup) {
            renumber(source, originalDate);
        }
        if (changed) {
            trip.increaseRevision();
        }
    }

    public void createMemo(Long planId, Long memberId, Long placeId, String memo) {
        lockOwnedTrip(planId, memberId);
        TripPlace place = findPlace(planId, placeId);
        place.createMemo(memo);
    }

    public void updateMemo(Long planId, Long memberId, Long placeId, String memo) {
        lockOwnedTrip(planId, memberId);
        TripPlace place = findPlace(planId, placeId);
        place.updateMemo(memo);
    }

    public void deleteMemo(Long planId, Long memberId, Long placeId) {
        lockOwnedTrip(planId, memberId);
        TripPlace place = findPlace(planId, placeId);
        place.deleteMemo();
    }

    private Trip lockOwnedTrip(Long planId, Long memberId) {
        return tripRepository.findLockedByIdAndMemberId(planId, memberId)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
    }

    private TripPlace findPlace(Long planId, Long placeId) {
        return tripPlaceRepository.findByIdAndTripId(placeId, planId)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_PLACE_NOT_FOUND));
    }

    private List<TripPlace> loadGroup(Long planId, LocalDate date) {
        return new ArrayList<>(tripPlaceRepository.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(planId, date));
    }

    private boolean renumber(List<TripPlace> group, LocalDate date) {
        boolean changed = false;
        for (int i = 0; i < group.size(); i++) {
            TripPlace place = group.get(i);
            int order = i + 1;
            if (!Objects.equals(place.getVisitDate(), date) || place.getVisitOrder() != order) {
                place.move(date, order);
                changed = true;
            }
        }
        return changed;
    }
}
