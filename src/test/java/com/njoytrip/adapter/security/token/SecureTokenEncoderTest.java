package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class SecureTokenEncoderTest {

	private final SecureTokenEncoder encoder = new SecureTokenEncoder();

	@Test
	void encodesSha256() {
		assertThat(encoder.encode("abc"))
			.isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}

	@Test
	void matches() {
		String hash = encoder.encode("refresh-token");

		assertThat(encoder.matches("refresh-token", hash)).isTrue();
		assertThat(encoder.matches("another-token", hash)).isFalse();
	}

	@Test
	void failsSha256() {
		try (MockedStatic<MessageDigest> digest = mockStatic(MessageDigest.class)) {
			digest.when(() -> MessageDigest.getInstance("SHA-256"))
				.thenThrow(new NoSuchAlgorithmException("SHA-256"));

			assertThatThrownBy(() -> encoder.encode("token"))
				.isInstanceOf(IllegalStateException.class);
		}
	}
}
