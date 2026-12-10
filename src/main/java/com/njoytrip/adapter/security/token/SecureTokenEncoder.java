package com.njoytrip.adapter.security.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

import com.njoytrip.application.auth.required.TokenEncoder;

@Component
public class SecureTokenEncoder implements TokenEncoder {

	@Override
	public String encode(String token) {
		return HexFormat.of().formatHex(hash(token));
	}

	@Override
	public boolean matches(String token, String tokenHash) {
		return MessageDigest.isEqual(
			hash(token),
			HexFormat.of().parseHex(tokenHash)
		);
	}

	private byte[] hash(String token) {
		try {
			return MessageDigest.getInstance("SHA-256")
				.digest(token.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256을 사용할 수 없습니다.");
		}
	}
}
