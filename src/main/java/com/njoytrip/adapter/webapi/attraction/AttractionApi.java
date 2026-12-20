package com.njoytrip.adapter.webapi.attraction;

import com.njoytrip.adapter.webapi.attraction.dto.AttractionMapper;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionCreateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionUpdateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionResponse;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionSummaryResponse;
import com.njoytrip.adapter.webapi.common.dto.CursorResponse;
import com.njoytrip.application.attraction.AttractionSlice;
import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.provider.AttractionRegister;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.enums.AttractionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequiredArgsConstructor
@Validated
@RequestMapping("/api/attractions")
public class AttractionApi {

	private final AttractionRegister attractionRegister;
	private final AttractionFinder attractionFinder;

	@PostMapping
	public ResponseEntity<AttractionResponse> create(@Valid @RequestBody AttractionCreateRequest request) {
		Attraction attraction = attractionRegister.create(
			AttractionMapper.toAttraction(request), AttractionMapper.toArticles(request));
		return ResponseEntity.created(URI.create("/api/attractions/" + attraction.getId()))
			.body(AttractionMapper.toResponse(attraction, attractionFinder.findArticles(attraction.getId())));
	}

	@GetMapping
	public ResponseEntity<CursorResponse<AttractionSummaryResponse>> search(
		@RequestParam(required = false) String name,
		@RequestParam(required = false) AttractionType type,
		@RequestParam(required = false) Long cursor,
		@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
	) {
		AttractionSlice result = attractionFinder.search(name, type, cursor, size);
		return ResponseEntity.ok(new CursorResponse<>(result.content().stream()
			.map(AttractionMapper::toSummaryResponse).toList(), result.nextCursor(), result.hasNext()));
	}

	@GetMapping("/{attractionId}")
	public ResponseEntity<AttractionResponse> findById(@PathVariable Long attractionId) {
		Attraction attraction = attractionFinder.findById(attractionId);
		return ResponseEntity.ok(AttractionMapper.toResponse(attraction,
			attractionFinder.findArticles(attractionId), attractionFinder.findDetails(attraction)));
	}

	@PatchMapping("/{attractionId}")
	public ResponseEntity<AttractionResponse> update(@PathVariable Long attractionId,
		@Valid @RequestBody AttractionUpdateRequest request) {
		Attraction attraction = attractionRegister.update(attractionId,
			AttractionMapper.toAttraction(request), AttractionMapper.toArticles(request));
		return ResponseEntity.ok(AttractionMapper.toResponse(attraction,
			attractionFinder.findArticles(attractionId)));
	}

	@DeleteMapping("/{attractionId}")
	public ResponseEntity<Void> delete(@PathVariable Long attractionId) {
		attractionRegister.delete(attractionId);
		return ResponseEntity.noContent().build();
	}
}
