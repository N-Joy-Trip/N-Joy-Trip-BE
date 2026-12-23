# 여행별 채팅 검증

| 요구사항 | 테스트 근거 |
|---|---|
| CHAT-01 | [ChatSenderTest](../../../src/test/java/com/njoytrip/application/chat/provider/ChatSenderTest.java)와 [ChatApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/chat/ChatApiTest.java)에서 질문 저장, 중복 접수 거부, 인증·소유권·CSRF 확인을 검증한다. |
| CHAT-02 | [ChatFinderTest](../../../src/test/java/com/njoytrip/application/chat/provider/ChatFinderTest.java)에서 커서 이동과 다른 여행 메시지 조회 거부를 확인한다. |
| CHAT-03 | [ChatApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/chat/ChatApiTest.java)에서 중간 응답과 완료 이벤트 순서, 완료 후 재접속, 최종 실패, 다른 회원의 접근 차단을 확인한다. |
| CHAT-04 | [ChatWorkerTest](../../../src/test/java/com/njoytrip/application/chat/ChatWorkerTest.java)에서 3회 실패 종료, 재시도 예약, 동시 작업 확보와 만료된 이전 시도의 갱신 거부를 확인한다. |
| CHAT-05·06 맥락 구성 | [ChatContextServiceTest](../../../src/test/java/com/njoytrip/application/chat/ChatContextServiceTest.java)에서 빈 여행, 최근 10쌍의 순서, 다른 여행 격리, 소유자 불일치, 최신 여행 정보, 재방문과 미지정 방문 정렬을 검증한다. ChatWorkerTest에서 재시도 시에도 맥락 전달을 확인한다. |
| CHAT-06 질문 해석 | [SsafyQuestionInterpreterTest](../../../src/test/java/com/njoytrip/adapter/integration/chat/SsafyQuestionInterpreterTest.java)에서 모의 HTTP 서버로 요청 횟수, Context 전달, 검색 조건 변환, 확인 질문, 잘못된 응답 및 외부 오류를 검증한다. AttractionCandidateFinderTest에서 주차 불가·미확인 후보를 반환 개수 제한 전에 제외하고 DB를 한 번만 조회하는지 검증한다. 실제 모델의 맥락 해석 품질은 아래 시나리오로 별도 확인한다. |

자동화 테스트는 HTTP/SSE 계약과 DB 상태를 검증한다. 브라우저에서는 프론트에서 여행을 선택해 질문을 제출하고, 말풍선에 중간 응답이 나타난 뒤 새로고침해 최종 답변이 유지되는지 확인한다.

## LLM·RAG 확장 검증 계획

[ChatSummaryServiceTest](../../../src/test/java/com/njoytrip/application/chat/ChatSummaryServiceTest.java)는 요약 배치 경계, 방별 격리, 실패 후 재처리, 원문 보존과 미완료 대화 처리 순서를 검증한다. 아래 표는 LLM·RAG 기능별 검증 기준이다. 기존 목 답변 기반 테스트 결과와 구분한다.

| 요구사항 | 검증 시나리오 |
|---|---|
| CHAT-05 | 긴 대화 초반의 이동 제약을 누적 요약에 남긴다. 최근 여러 차례의 대화에 해당 문장이 없어도 추천에 반영되고 원문은 조회 가능하다. 요약을 재시도해도 같은 구간이 한 번만 반영되는지 확인한다. |
| CHAT-06 | 속초 해변 제안에 이은 `비 오면?`은 속초 실내 장소 검색으로 해석한다. 날짜나 지역이 기존 일정에서 확인되면 추가로 묻지 않고, 확인할 수 없으면 부족한 조건만 묻는다. |
| CHAT-07 | 실제 소개가 저장된 로컬 샘플 100건을 색인하고 다시 실행한다. 동일 문서 수, 변경된 소개만 재임베딩, 필터 값만 변경한 경우 벡터 재사용, 삭제 반영, 실패 후 재실행을 확인한다. 소개가 없는 장소는 기존 검색에서 찾을 수 있는지 확인한다. 임베딩 장애 중 관광지 DB 조회와 기존 지도 검색을 확인한다. |
| CHAT-08 | 장소명 오타·동명 장소·의미 검색 질문을 고정해 키워드 단독과 결합 검색의 상위 5개 후보를 비교한다. 벡터 장애 시 키워드 전환, 후보 없음, DB에 운영시간이 비어 있는 경우, 다른 여행의 정보 차단을 확인한다. |
| CHAT-09 | 지역·유형 필터를 적용한 OpenSearch 후보를 대상으로 검증한다. 미등록 장소 ID, 후보 밖 ID, 여행 기간 밖 날짜, 중복 장소, 휴무일과 영업·휴게시간 충돌을 확인한다. 운영정보가 없거나 해석이 어려우면 확정 시간대에 자동 배치하지 않는다. 정상 제안은 승인 전 일정을 그대로 유지하고, SSE 재접속 후에도 조회할 수 있다. |
| CHAT-10 | 동시 또는 반복 승인 시 변경이 한 번만 반영되는지 확인한다. 타인의 제안 및 생성 후 일정이 바뀐 제안은 거부한다. 제안 저장 후 DB에 휴무일이 추가되거나 영업시간이 바뀌면 승인 시 다시 검증해 반영을 보류한다. |

검색 품질은 같은 질문과 정답 후보를 사용해 비교한다. 답변 검증에서는 근거로 사용한 관광지 ID와 DB 필드를 기록하고, 운영 지연은 첫 SSE 조각과 최종 답변까지의 시간을 따로 본다.
