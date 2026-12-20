package com.njoytrip.application.attraction.required;

import java.util.List;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.njoytrip.domain.attraction.AttractionArticle;

public interface AttractionArticleRepository extends Repository<AttractionArticle, Long> {
	AttractionArticle save(AttractionArticle attractionArticle);

	boolean existsByAttractionIdAndArticleId(Long attractionId, Long articleId);

	@Modifying
	@Query("delete from AttractionArticle link where link.attraction.id = :attractionId")
	void deleteAllByAttractionId(@Param("attractionId") Long attractionId);

	@Query("select link from AttractionArticle link join fetch link.article where link.attraction.id = :attractionId")
	List<AttractionArticle> findAllByAttractionId(@Param("attractionId") Long attractionId);
}
