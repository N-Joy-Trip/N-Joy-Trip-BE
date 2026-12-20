# 인증과 온보딩 검증

| 요구사항 | 테스트 근거 |
|---|---|
| AUTH-01 | [GoogleLoginSuccessHandlerTest](../../../src/test/java/com/njoytrip/adapter/security/oauth/GoogleLoginSuccessHandlerTest.java)에서 신규·대기·활성·비활성 회원의 분기와 쿠키를 확인한다. |
| AUTH-02 | [MemberLifeCycleTest](../../../src/test/java/com/njoytrip/application/member/provider/MemberLifeCycleTest.java)와 [TokenLifeCycleTest](../../../src/test/java/com/njoytrip/application/auth/provider/TokenLifeCycleTest.java)에서 온보딩과 중복 닉네임 거부를 확인한다. |
| AUTH-03 | [TokenFinderTest](../../../src/test/java/com/njoytrip/application/auth/provider/TokenFinderTest.java)에서 유효하지 않거나 차단된 토큰을 확인한다. [ChatApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/chat/ChatApiTest.java)에서 인증 쿠키 누락과 CSRF 누락을 확인한다. |
| AUTH-04·05 | [TokenLifeCycleTest](../../../src/test/java/com/njoytrip/application/auth/provider/TokenLifeCycleTest.java)와 [TokenApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/auth/TokenApiTest.java)에서 토큰 교체, 이전 토큰 재사용 거부, 로그인 불일치와 로그아웃을 확인한다. |

Google 실계정 로그인과 운영 도메인의 세션·쿠키 전달은 브라우저 환경에서 별도로 확인한다.
