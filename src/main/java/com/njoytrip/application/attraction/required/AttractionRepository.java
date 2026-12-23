package com.njoytrip.application.attraction.required;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.persistence.LockModeType;

public interface AttractionRepository extends Repository<Attraction, Long> {
	List<Attraction> findAll();

	List<Attraction> findAllByIdIn(Collection<Long> ids);

	@Query("select a.id from Attraction a where a.coordinate.latitude between :south and :north "
		+ "and a.coordinate.longitude between :west and :east")
	List<Long> findIdsInsideBounds(double south, double north, double west, double east);

	Optional<Attraction> findById(Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select attraction from Attraction attraction where attraction.id = :id")
	Optional<Attraction> findForDetailsUpdate(@Param("id") Long id);

	@Query(value = """
		select * from attraction
		where regexp_like(content_id, '^[0-9]+$')
		and type <> 'FESTIVAL'
		and details_synced_at is null
		order by id
		""", nativeQuery = true)
	List<Attraction> findPendingDetails(Pageable pageable);

	Attraction save(Attraction attraction);

	void delete(Attraction attraction);

	Optional<Attraction> findByContentId(String contentId);

	List<Attraction> findByContentIdIn(Collection<String> contentIds);

	@Query("""
		select attraction from Attraction attraction
		where attraction.type <> FESTIVAL
		and (:name is null or lower(attraction.name) like lower(concat('%', :name, '%')))
		and (:type is null or attraction.type = :type)
		and (:cursor is null or attraction.id < :cursor)
		order by attraction.id desc
		""")
	List<Attraction> search(@Param("name") String name, @Param("type") AttractionType type,
		@Param("cursor") Long cursor, Pageable pageable);
}
