# 관광지 관리와 검색 검증

| 요구사항 | 테스트 근거 |
|---|---|
| AT-01 | [AttractionFinderTest](../../../src/test/java/com/njoytrip/application/attraction/provider/AttractionFinderTest.java)와 [AttractionRepositoryTest](../../../src/test/java/com/njoytrip/application/attraction/required/AttractionRepositoryTest.java)에서 조건 검색과 커서 페이지를 확인한다. |
| AT-02·03 | [AttractionApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/AttractionApiTest.java)와 [AttractionSecurityTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/AttractionSecurityTest.java)에서 API 응답, 관리자 등록, 일반 회원의 등록 거부를 확인한다. |
| AT-04 | [AttractionRegisterTest](../../../src/test/java/com/njoytrip/application/attraction/provider/AttractionRegisterTest.java)에서 중복 콘텐츠 ID, 기사 재사용, 관광지 삭제 시 기사 보존을 확인한다. |
