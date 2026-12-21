package com.njoytrip.adapter.integration.batch.embedding;

record AttractionEmbeddingSource(long id, String name, String description, String type, String address) {

	String embeddingText() {
		return name.strip() + "\n" + description.strip();
	}
}
