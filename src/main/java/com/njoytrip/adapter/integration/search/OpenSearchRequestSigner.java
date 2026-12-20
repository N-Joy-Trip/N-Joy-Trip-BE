package com.njoytrip.adapter.integration.search;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.http.ContentStreamProvider;
import software.amazon.awssdk.http.SdkHttpMethod;
import software.amazon.awssdk.http.SdkHttpRequest;
import software.amazon.awssdk.http.auth.aws.signer.AwsV4HttpSigner;

record OpenSearchRequestSigner(AwsCredentialsProvider credentials, String region)
	implements ClientHttpRequestInterceptor {

	private static final AwsV4HttpSigner SIGNER = AwsV4HttpSigner.create();

	@Override
	public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
		throws IOException {
		var sdkRequest = SdkHttpRequest.builder().uri(request.getURI())
			.method(SdkHttpMethod.fromValue(request.getMethod().name()));
		if (request.getHeaders().getContentType() != null) {
			sdkRequest.putHeader(HttpHeaders.CONTENT_TYPE, request.getHeaders().getContentType().toString());
		}

		var signed = SIGNER.sign(sign -> sign.request(sdkRequest.build())
			.identity(credentials.resolveCredentials())
			.payload(ContentStreamProvider.fromByteArrayUnsafe(body))
			.putProperty(AwsV4HttpSigner.SERVICE_SIGNING_NAME, "es")
			.putProperty(AwsV4HttpSigner.REGION_NAME, region));

		signed.request().headers().forEach((name, values) -> {
			if (!HttpHeaders.HOST.equalsIgnoreCase(name)) {
				request.getHeaders().put(name, values);
			}
		});
		return execution.execute(request, body);
	}
}
