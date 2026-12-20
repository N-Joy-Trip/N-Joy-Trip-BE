# 관광지 관리와 검색 검증

| 요구사항 | 테스트 근거 |
|---|---|
| AT-01 | [AttractionFinderTest](../../../src/test/java/com/njoytrip/application/attraction/provider/AttractionFinderTest.java)와 [AttractionRepositoryTest](../../../src/test/java/com/njoytrip/application/attraction/required/AttractionRepositoryTest.java)에서 조건 검색과 커서 페이지를 확인한다. |
| AT-02·03 | [AttractionApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/AttractionApiTest.java)와 [AttractionSecurityTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/AttractionSecurityTest.java)에서 API 응답, 관리자 등록, 일반 회원의 등록 거부를 확인한다. |
| AT-04 | [AttractionRegisterTest](../../../src/test/java/com/njoytrip/application/attraction/provider/AttractionRegisterTest.java)에서 중복 콘텐츠 ID, 기사 재사용, 관광지 삭제 시 기사 보존을 확인한다. |
| AT-05·06 | [ElasticsearchAttractionSearchTest](../../../src/test/java/com/njoytrip/adapter/integration/search/ElasticsearchAttractionSearchTest.java)와 [AttractionSearchRequestTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/dto/request/AttractionSearchRequestTest.java)에서 검색 필드, 자동완성, 지도 범위·최소 반경, 커서 이동과 잘못된 입력을 확인한다. |
| AT-07 | [AttractionSearchOutboxTest](../../../src/test/java/com/njoytrip/adapter/integration/search/AttractionSearchOutboxTest.java)에서 CRUD 작업 기록, 롤백, 검색 엔진 장애 후 재시도, 재색인과 기사 작업의 순서를 확인한다. [OpenSearchRequestSignerTest](../../../src/test/java/com/njoytrip/adapter/integration/search/OpenSearchRequestSignerTest.java)에서 AWS 요청 서명을 확인한다. |

## 운영 배포 확인

- 운영 MySQL의 관광지 49,759건을 OpenSearch에 색인했다. `서울 숲`으로 일반 검색·자동완성·지도 영역 검색을 호출하고 서울숲 상세 응답을 확인했다.
- 운영 OpenSearch에서는 임시 테스트 문서로 소개에만 있는 키워드가 검색되는 것을 확인했다. 운영의 실제 소개 수집 건수는 [동기화 검증](../006-attraction-sync/verification.md)에 기록한다.
- 첫 색인에서 검색 인덱스 갱신 호출이 한 번 타임아웃됐다. 재시도에서 초기 색인을 완료했고 이후 운영 기동에는 기존 별칭을 사용하도록 설정했다.

배포 근거 · [백엔드 PR #50](https://github.com/N-Joy-Trip/N-Joy-Trip-BE/pull/50) · [프론트 PR #23](https://github.com/N-Joy-Trip/N-Joy-Trip-FE/pull/23)
