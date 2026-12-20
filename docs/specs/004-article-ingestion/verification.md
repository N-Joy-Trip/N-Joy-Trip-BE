# 여행기사 수집 검증

| 요구사항 | 테스트 근거 |
|---|---|
| ING-01 | [AttractionArticleBatchTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/article/AttractionArticleBatchTest.java)에서 배치 Job을 실행해 저장 결과를 검증한다. 실제 운영 예약 시각은 배포 환경에서 확인한다. |
| ING-02 | [TravelArticleClientTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/article/TravelArticleClientTest.java)에서 사이트맵과 기사 상세 파싱, 빈 응답, DOCTYPE이 포함된 XML 거부를 확인한다. |
| ING-03·04 | [AttractionArticleBatchTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/article/AttractionArticleBatchTest.java)에서 기사 적재, 기존 URL·연결 재사용, 짧거나 중복된 관광지 이름 처리 규칙을 확인한다. |

외부 사이트 응답은 테스트에서 대역으로 제공한다. 실제 응답 형식과 운영 스케줄은 별도로 확인한다.
