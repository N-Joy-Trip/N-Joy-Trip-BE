package com.njoytrip.application.attraction.required;

import java.util.Collection;
import java.util.Optional;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.njoytrip.domain.attraction.enums.AttractionType;

import com.njoytrip.domain.attraction.Attraction;

public interface AttractionRepository extends Repository<Attraction, Long> {
	List<Attraction> findAll();

	Optional<Attraction> findById(Long id);

	Attraction save(Attraction attraction);

	void delete(Attraction attraction);

	Optional<Attraction> findByContentId(String contentId);

	List<Attraction> findByContentIdIn(Collection<String> contentIds);

	@Query("""
		select attraction from Attraction attraction
		where (:name is null or lower(attraction.name) like lower(concat('%', :name, '%')))
		and (:type is null or attraction.type = :type)
		and (:cursor is null or attraction.id < :cursor)
		order by attraction.id desc
		""")
	List<Attraction> search(@Param("name") String name, @Param("type") AttractionType type,
		@Param("cursor") Long cursor, Pageable pageable);
}
