package com.njoytrip.application.auth.required;

public interface TokenEncoder {

	String encode(String token);

	boolean matches(String token, String tokenHash);
}
