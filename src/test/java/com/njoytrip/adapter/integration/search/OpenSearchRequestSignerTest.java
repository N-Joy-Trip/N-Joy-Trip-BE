package com.njoytrip.adapter.integration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;

class OpenSearchRequestSignerTest {

	@Test
	void signsPayloadWithTheOpenSearchServiceAndSessionCredentials() {
		var signer = new OpenSearchRequestSigner(
			() -> AwsSessionCredentials.create("test-key-id", "test-secret", "test-session"), "ap-northeast-2");
		var builder = RestClient.builder().requestInterceptor(signer);
		var server = MockRestServiceServer.bindTo(builder).build();
		String url = "https://search.example.test/index/_doc/12?require_alias=true";
		server.expect(requestTo(url))
			.andExpect(header("Authorization", Matchers.containsString("/ap-northeast-2/es/aws4_request")))
			.andExpect(header("X-Amz-Security-Token", "test-session"))
			.andRespond(withSuccess());

		assertThat(builder.build().put().uri(url).contentType(MediaType.APPLICATION_JSON)
			.body("{\"name\":\"서울숲\"}").retrieve().toBodilessEntity().getStatusCode().is2xxSuccessful()).isTrue();
		server.verify();
	}
}
