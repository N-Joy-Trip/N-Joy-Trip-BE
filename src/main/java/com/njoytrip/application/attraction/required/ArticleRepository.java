package com.njoytrip.application.attraction.required;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.njoytrip.domain.attraction.Article;

public interface ArticleRepository extends Repository<Article, Long> {
	Optional<Article> findByUrl(String url);

	Article save(Article article);
}
