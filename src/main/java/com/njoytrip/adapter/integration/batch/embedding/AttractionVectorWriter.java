package com.njoytrip.adapter.integration.batch.embedding;

import java.util.ArrayList;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import com.njoytrip.adapter.integration.search.AttractionVectorIndex;
import com.njoytrip.adapter.integration.search.AttractionVectorIndex.Document;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
class AttractionVectorWriter implements ItemWriter<AttractionEmbeddingSource>, StepExecutionListener {

	private final EmbeddingModel embeddingModel;
	private final AttractionVectorIndex attractionVectorIndex;

	@Override
	public void beforeStep(StepExecution stepExecution) {
		attractionVectorIndex.ensureExists();
	}

	@Override
	public void write(Chunk<? extends AttractionEmbeddingSource> chunk) {
		var attractions = chunk.getItems();
		var vectors = embeddingModel.embed(attractions.stream().map(AttractionEmbeddingSource::embeddingText).toList());
		if (vectors.size() != attractions.size()) {
			throw new IllegalStateException("임베딩 응답 건수가 요청 건수와 다릅니다.");
		}

		var documents = new ArrayList<Document>(attractions.size());
		for (int i = 0; i < attractions.size(); i++) {
			var attraction = attractions.get(i);
			float[] vector = vectors.get(i);
			if (vector.length != AttractionVectorIndex.DIMENSIONS) {
				throw new IllegalStateException("임베딩 벡터의 차원이 인덱스 설정과 다릅니다.");
			}
			documents.add(new Document(attraction.id(), attraction.type(), attraction.address(), vector));
		}
		attractionVectorIndex.upsert(documents);
	}
}
