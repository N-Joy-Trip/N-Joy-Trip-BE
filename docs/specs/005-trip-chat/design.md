# 여행별 채팅 설계

```mermaid
sequenceDiagram
    participant Web as 여행 채팅 화면
    participant API as ChatApi
    participant DB as MySQL
    participant Worker as ChatWorker
    participant Bot as MockTravelChatBot
    participant SSE as ChatMessageStream

    Web->>API: 질문 POST
    API->>DB: 여행 소유권 확인, 질문 PENDING 저장
    API-->>Web: 202 Accepted와 메시지 ID
    Web->>API: 메시지 SSE 구독
    API->>SSE: 구독 등록
    SSE->>DB: 여행 소유권과 메시지 재확인
    alt 이미 완료 또는 최종 실패
        SSE-->>Web: 저장된 결과를 answer로 전송
    else 답변 대기
        Worker->>DB: 폴링으로 메시지 확보, PROCESSING 기록
        Worker->>Bot: 질문과 최근 완료 대화 전달
        loop 답변 조각 생성
            Bot-->>Worker: 텍스트 조각
            Worker->>SSE: 지금까지 생성한 텍스트
            SSE-->>Web: partial
        end
        alt 답변 생성 성공
            Worker->>DB: 전체 답변 저장 및 COMPLETED
            Worker->>SSE: 완료 이벤트
            SSE-->>Web: answer 전송 후 구독 종료
        else 재시도 가능
            Worker->>DB: PENDING과 다음 시도 시각 기록
        else 최종 실패
            Worker->>DB: FAILED 저장
            Worker->>SSE: 실패 이벤트
            SSE-->>Web: answer 전송 후 구독 종료
        end
    end
```

- **CHAT-01·02** 여행마다 채팅방을 하나 연결한다. 질문 저장과 조회는 `ChatMessageRepository`를 사용한다. Flyway V9에 채팅방과 메시지 테이블을 정의한다.
- **CHAT-03** 워커가 발생시킨 애플리케이션 이벤트를 `ChatMessageStream`이 받아 메시지별 `SseEmitter`로 보낸다. `partial`은 누적 텍스트이고 `answer`는 최종 상태와 답변이다. 중간 조각은 메모리에서 전달하며, 답변 본문은 완료 시 DB에 저장한다. 구독은 25초 뒤 종료될 수 있고, 재접속 시 DB의 완료 상태를 확인한다. 구독 목록은 인스턴스 메모리에 있어 즉시 이벤트 전달은 같은 인스턴스 내부에서 이뤄진다.
- **CHAT-04** 워커는 한 차례 처리가 끝난 뒤 1초 후 다시 조회한다. 최대 20건을 한 건씩 처리하며, 작업 확보 후 답변을 생성하는 동안 DB 트랜잭션을 유지하지 않는다. 처리 기한은 120초다. 생성 실패 후 1초·2초부터 각각 다시 확보할 수 있고, 세 번째 실패는 `FAILED`로 저장한다. 갱신 조건에 메시지 ID와 시도 번호를 포함한다.
- 실행하려면 로컬 백엔드에 `CHAT_ENABLED=true`를 설정한다. 기본값은 `false`다.

코드 · [ChatApi.java](../../../src/main/java/com/njoytrip/adapter/webapi/chat/ChatApi.java) · [ChatWorker.java](../../../src/main/java/com/njoytrip/application/chat/ChatWorker.java) · [ChatMessageStream.java](../../../src/main/java/com/njoytrip/adapter/webapi/chat/ChatMessageStream.java) · [Flyway V9](../../../src/main/resources/db/migration/V9__create_chat.sql)
