package com.njoytrip.application.attraction.required;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.jpa.repository.Query;

import com.njoytrip.domain.attraction.Article;

public interface ArticleRepository extends PagingAndSortingRepository<Article, Long> {
	Optional<Article> findByUrl(String url);
	Optional<Article> findByCotId(String cotId);

	@Query("select article.cotId from Article article where article.cotId is not null")
	List<String> findAllCotIds();

	Article save(Article article);
}
