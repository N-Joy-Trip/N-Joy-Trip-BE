# 여행별 채팅 검증

| 요구사항 | 테스트 근거 |
|---|---|
| CHAT-01 | [ChatSenderTest](../../../src/test/java/com/njoytrip/application/chat/provider/ChatSenderTest.java)와 [ChatApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/chat/ChatApiTest.java)에서 질문 저장, 중복 접수 거부, 인증·소유권·CSRF 확인을 검증한다. |
| CHAT-02 | [ChatFinderTest](../../../src/test/java/com/njoytrip/application/chat/provider/ChatFinderTest.java)에서 커서 이동과 다른 여행 메시지 조회 거부를 확인한다. |
| CHAT-03 | [ChatApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/chat/ChatApiTest.java)에서 중간 응답과 완료 이벤트 순서, 완료 후 재접속, 최종 실패, 다른 회원의 접근 차단을 확인한다. |
| CHAT-04 | [ChatWorkerTest](../../../src/test/java/com/njoytrip/application/chat/ChatWorkerTest.java)에서 3회 실패 종료, 재시도 예약, 동시 작업 확보와 만료된 이전 시도의 갱신 거부를 확인한다. |

자동화 테스트는 HTTP/SSE 계약과 DB 상태를 검증한다. 브라우저에서는 프론트에서 여행을 선택해 질문을 제출하고, 말풍선에 중간 응답이 나타난 뒤 새로고침해 최종 답변이 유지되는지 확인한다.
