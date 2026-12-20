package com.njoytrip.adapter.integration.batch;

import java.util.UUID;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class IngestionScheduler {

	private final JobOperator jobOperator;
	private final Job attractionArticleJob;

	@Scheduled(cron = "${attraction.article.cron}", zone = "Asia/Seoul")
	public void run() throws JobExecutionException {
		var parameters = new JobParametersBuilder()
			.addString("runId", UUID.randomUUID().toString())
			.toJobParameters();
		jobOperator.start(attractionArticleJob, parameters);
	}
}
