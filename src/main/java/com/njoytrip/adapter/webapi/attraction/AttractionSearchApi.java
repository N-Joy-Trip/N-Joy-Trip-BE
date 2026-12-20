package com.njoytrip.adapter.webapi.attraction;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionSearchRequest;
import com.njoytrip.application.attraction.provider.AttractionSearch;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/attractions")
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class AttractionSearchApi {

	private final AttractionSearch attractionSearch;

	@GetMapping("/search")
	public ResponseEntity<AttractionSearch.Page> search(@Valid @ModelAttribute AttractionSearchRequest request) {
		return ResponseEntity.ok(attractionSearch.find(request.toCriteria()));
	}

	@GetMapping("/suggestions")
	public ResponseEntity<List<AttractionSearch.Result>> suggest(@RequestParam @Size(max = 100) String q,
		@RequestParam(required = false) AttractionType type) {
		return ResponseEntity.ok(attractionSearch.suggest(q, type));
	}
}
