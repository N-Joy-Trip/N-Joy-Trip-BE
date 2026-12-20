# TourAPI 관광지 동기화 검증

| 요구사항 | 테스트 근거 |
|---|---|
| SYNC-01·02·03 | [AttractionSyncBatchTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/attraction/AttractionSyncBatchTest.java)에서 기존 콘텐츠 ID 갱신, 신규 추가, 필수 좌표가 없는 데이터 제외를 확인한다. |
| SYNC-04 | [AttractionDetailPersistenceTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/attraction/AttractionDetailPersistenceTest.java)에서 같은 Step의 소개·운영정보 저장을 확인한다. [AttractionApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/attraction/AttractionApiTest.java)에서 저장된 상세 응답 형식을 확인한다. |
| SYNC-05·06 | [AttractionApiClientTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/attraction/AttractionApiClientTest.java)와 [AttractionDetailPersistenceTest](../../../src/test/java/com/njoytrip/adapter/integration/batch/attraction/AttractionDetailPersistenceTest.java)에서 정상 빈 응답과 HTTP 429의 구분, 실패 후 미수집 상태 유지를 확인한다. |

## 실행 결과

- 로컬 재실행에서 전국 7개 유형의 관광지 49,759건을 동기화하고 검색 재색인과 기사 재매칭까지 완료했다.
- TourAPI 상세는 첫 요청에 HTTP 429와 일일 호출 한도 초과 코드 22를 반환했다. 해당 회차의 TourAPI 상세 저장은 0건이었다.
- 별도 공공데이터를 매칭해 로컬에 소개 590건과 운영시간 578건을 채웠다. 이 데이터는 로컬 검증에 사용했다. [관광지 표준데이터](https://www.data.go.kr/data/15021141/standard.do) · [박물관·미술관 표준데이터](https://www.data.go.kr/data/15017323/standard.do) · [제천시 관광지정보](https://www.data.go.kr/data/15137147/fileData.do)
- 운영 배포 시 Flyway V12 적용과 관광지 49,759건 유지를 확인했다. 운영의 저장된 소개는 당시 0건이었다. [백엔드 배포 실행](https://github.com/N-Joy-Trip/N-Joy-Trip-BE/actions/runs/50663601852)
