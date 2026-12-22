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
        Worker->>Bot: 현재 질문, 최근 완료 대화와 여행 일정 전달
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

### 현재 대화 맥락 구성 (CHAT-05·06)

[ChatContextService](../../../src/main/java/com/njoytrip/application/chat/ChatContextService.java)는 워커가 확보한 메시지 ID로 방과 여행을 함께 읽고 두 소유자가 일치하는지 확인한다. 현재 메시지보다 ID가 작은 같은 방의 완료 대화 중 최근 5쌍을 오래된 순서로 전달한다. 여행 제목과 기간은 현재 Trip에서 읽는다.

방문 목록은 관광지와 조인해 방문 ID, 관광지 ID, 이름, 방문일, 방문 순서만 한 번에 조회한다. 날짜와 방문 순서로 정렬하고 날짜 미지정 방문은 마지막에 둔다. 같은 관광지를 재방문하면 방문 ID로 구분한다. 읽기 트랜잭션이 끝난 뒤 워커가 ChatContext를 ChatBot에 전달한다. 누적 요약은 연동 전까지 null이다.

### 질문 해석 (CHAT-06, #74)

`CHAT_INTERPRETATION_ENABLED=true`와 `GMS_KEY`를 설정하면 `ChatQuestionInterpreter` 빈을 사용할 수 있다.
`SSAFY_CHAT_COMPLETIONS_URL` 기본값은 `https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions`,
`SSAFY_CHAT_MODEL` 기본값은 `gpt-5.4-mini`다. 키는 로컬 실행 환경에서만 주입한다.

RAG 담당 코드는 워커가 만든 `ChatContext`로 `interpreter.interpret(context)`를 호출한다.
한 번의 요청에 현재 질문, 최근 대화, 요약, 일정이 외부 모델로 전달된다.
모델 지시와 사용자 데이터를 분리하고 JSON Schema로 응답 구조를 지정한다.
`InterpretedQuestion`의 일차는 1부터 시작한다. `constraints`는 필수 제약, `preferences`는 선호 조건이다.
`toCriteria(limit)`는 검색 문장과 지역·유형, 주차 필수 여부를 전달한다.
특정 장소 정보는 이름으로 검색하고 모델이 추측한 유형은 적용하지 않는다.
주차가 필수이면 검색 후보를 MySQL에서 일괄 조회한 뒤 주차 가능이 명시된 곳만 남기고 반환 개수를 제한한다.
주차가 선호일 때는 필터링하지 않는다. 한식 여부 등 정형화되지 않은 조건은 후속 후보 검증 및 답변 생성에 사용한다.
추가 질문이 필요하거나 의도가 OTHER이면 검색 조건을 반환하지 않는다.
외부 호출 실패나 유효하지 않은 응답은 예외로 전달하며, 답변 생성과 SSE 연결은 별도 작업이다.
기존 MockTravelChatBot은 해석기를 자동 호출하지 않는다.

## LLM·RAG 확장 설계

**설계안.** 기존 `ChatWorker`가 질문을 확보하고 `ChatMessageStream`이 SSE를 전송하는 구조를 재사용한다. 임베딩 배치, 누적 대화 요약, RAG, 일정 승인 기능은 구현 예정 범위다.

### 관광지 임베딩 배치

- `attractionEmbeddingJob`을 기존 `attractionArticleJob`과 별도 Job으로 실행한다. 임베딩 API 장애나 호출 한도는 관광지 동기화·기사 수집 Job에 전파되지 않는다.
- MySQL에 소개가 저장된 관광지를 ID 순서로 읽는다. **소개글만** 임베딩 입력으로 사용하고, 요청을 묶어서 보낸다. 장소명과 주소는 기존 OpenSearch 키워드 검색에서 사용한다. 소개글이 없는 장소도 기존 검색으로 찾을 수 있다.
- 챗봇용 OpenSearch 인덱스에 `attractionId`를 문서 ID로 사용한다. 지역·유형, 벡터, 임베딩 모델 버전, 소개글 변경 여부를 확인할 값을 저장한다. 질문과 문서는 같은 모델·버전·차원으로 임베딩한다.
- 초기 적재는 로컬 샘플부터 시작한다. 재실행 시 색인에 성공한 동일 소개글은 다시 임베딩하지 않고, 실패한 문서는 재처리 대상으로 남긴다. 자동 갱신을 붙일 때 신규·수정된 소개글만 임베딩하고, 지역·유형만 바뀌면 필터 값만 갱신한다. 삭제되거나 소개가 제거된 장소의 벡터는 정리한다. 모델이나 차원이 바뀌면 새 인덱스를 검증한 후 챗봇용 별칭을 전환한다.

```mermaid
sequenceDiagram
    participant Job as attractionEmbeddingJob
    participant DB as MySQL
    participant Embed as EmbeddingModel
    participant OS as OpenSearch 챗봇 인덱스

    Job->>DB: 소개가 있는 관광지를 ID 순으로 조회
    loop 적재 배치
        Job->>OS: 현재 색인된 소개글과 모델 버전 확인
        Job->>Embed: 신규·변경된 소개글만 묶어 요청
        alt 임베딩과 색인 성공
            Embed-->>Job: 장소 벡터
            Job->>OS: 관광지 ID로 Bulk Upsert
            OS-->>Job: 문서별 처리 결과
        else 요청 또는 저장 실패
            Job->>Job: 실패 건 기록과 재시도
        end
    end
```

첫 임베딩 후보는 KURE-v3 1,024차원이다. 한국어 여행 질문으로 검색 결과를 검증한 뒤 모델과 차원을 확정한다.

### 대화 맥락과 질문 해석

- **여행별 대화 원문은 전부 보존한다.** 입력이 길어지면 오래된 완료 대화를 누적 요약으로 압축하고 최근 원문은 유지한다. 요약에는 동행자, 이동 제약, 선호, 제외한 장소, 미확정 조건을 남긴다. 마지막으로 요약한 메시지 ID를 기록해 다음 갱신에서 이미 반영한 구간을 반복하지 않는다.
- 여행 ID와 회원은 서버에서 확인한다. 질문에 필요한 일정 정보만 MySQL에서 읽는다. 실제로 반영된 일정과 대화 요약이 어긋나면 DB 일정으로 판단한다.
- 한 번의 해석으로 의도, 검색 문장, 필수 조건, 선호, 추가 확인 항목을 만든다. 원래 질문은 최종 답변에도 전달한다. 예를 들어 직전에 속초 둘째 날 해변을 제안한 뒤 `비 오면?`이 들어오면 **속초 둘째 날 해변을 대체할 실내 장소 추천**으로 해석한다.

### 누적 요약 실행

`CHAT_SUMMARY_ENABLED=true`와 `GMS_KEY`를 설정하면 답변 저장과 완료 이벤트의 SSE 처리 후 요약을 시도한다. 요약은 GMS의 Gemini API를 호출하며 `CHAT_SUMMARY_MODEL` 기본값은 `gemini-3.1-flash-lite`다. 현재 워커는 요약 요청이 끝난 뒤 다음 작업을 시작한다.

체크포인트 뒤 완료 대화가 10쌍 이상이면 가장 오래된 5쌍과 기존 요약을 모델에 전달한다. 모델 호출은 DB 잠금 없이 수행한다. 저장 시 채팅방 행을 잠그고 체크포인트가 그대로일 때만 요약과 진행 지점을 함께 갱신한다. 오래된 미완료 대화를 건너뛰지 않으며, 실패하면 다음 답변 완료 시 다시 시도한다. Context에는 요약 이후의 완료 대화 원문을 모두 포함한다.

### 검색·답변·승인

| 의도 | 처리 흐름 |
|---|---|
| 특정 장소 정보 | 화면에서 받은 장소 ID를 확인하거나 기존 OpenSearch로 장소를 특정한다. 동명 장소가 모호하면 확인 질문을 하고, 소개·운영정보는 MySQL에서 읽는다. |
| 장소 추천 | 지역·유형 등 필수 조건을 적용해 키워드 검색과 벡터 검색을 수행한다. 두 결과는 순위를 기준으로 합치고 장소 ID로 중복을 제거한다. 상위 후보의 최신 상세는 MySQL에서 읽는다. |
| 일정 생성 | 추천과 같은 후보 검색을 사용한다. 장소 ID, 방문일, 방문 시작·종료 시간, 순서, 이유가 포함된 제안을 생성하고 서버 검증을 거쳐 저장한다. |
| 정보 부족 | 답을 바꾸는 필수 조건이 여행이나 대화에도 없을 때 그 조건만 물어본다. 선호는 검색 순위에 반영하고 필수 필터는 그대로 적용한다. |

벡터 검색이 실패하면 키워드 후보로 진행한다. 조건에 맞는 후보가 없으면 조건 조정을 안내하고, 운영정보가 비어 있으면 확인이 필요하다고 답한다. 장소 링크는 서버가 검증된 ID로 구성한다. 일반 답변은 기존 SSE로 조각을 전송하고 최종 답변을 저장한다. 일정 제안은 검증 후 답변과 함께 저장해 재접속 시에도 미리볼 수 있게 한다.

### 일정 후보와 방문 가능 시간 검증

1. OpenSearch는 장소명·주소 키워드와 소개글 벡터로 후보를 찾는다. 지역·유형 등 메타데이터 필터를 적용해 후보를 좁힌다.
2. 서버는 후보의 휴무일과 운영시간을 MySQL에서 한 번에 읽는다. 방문 날짜가 이미 정해졌다면 휴무가 확실한 후보를 먼저 제외하고, 확인 가능한 영업 구간을 일정 제안 생성에 전달한다.
3. LLM이 제안한 방문 시작·종료 시간을 서버에서 검증한다. 방문 전체가 같은 영업 구간에 들어야 하며, 휴무일이나 브레이크타임에 걸리면 해당 시간대의 배치를 제외하거나 대안을 제시한다. 운영정보가 비어 있거나 문자열을 해석하기 어려우면 **운영정보 확인 필요**로 표시하고 확정 시간대에 자동 배치하지 않는다.
4. 승인 요청을 받으면 기존 일정과 MySQL의 최신 운영정보를 다시 확인한다. 방문이 불가능해졌다면 반영을 보류하고 재제안을 안내한다. 현재 일정 장소는 날짜와 순서를 저장하므로, 첫 구현에서 방문 시작·종료 시간은 제안 검증과 미리보기에 사용한다.

#### 일정 제안 저장과 미리보기

`CHAT_PROPOSAL_ENABLED=true`는 질문 해석과 관광지 검색이 활성화된 환경에서 사용합니다. 일정 생성·변경 의도에 대해 Spring AI로 구조화 응답을 받고, DB 관광지 정보와 요청 당시 여행 Revision을 검증합니다. 제안의 전후 스냅샷과 채팅 메시지의 `proposalId`는 같은 트랜잭션에서 저장합니다.

여행 소유자는 `GET /api/trips/plans/{planId}/proposals/{proposalId}`로 전후 방문 목록을 볼 수 있습니다. 완료 SSE와 메시지 조회가 같은 제안 ID를 반환합니다. 기존 방문은 원본 방문 ID와 메모를 스냅샷에 저장합니다. 운영정보를 확인해야 하는 방문이나 일정 시각이 바뀐 장소를 확정할 수 없으면 제안을 저장하는 대신 채팅에 이유를 표시합니다.

#### 일정 제안 승인

여행 소유자는 `POST /api/trips/plans/{planId}/proposals/{proposalId}/approval`로 제안을 반영합니다. 여행 행을 잠근 뒤 이미 반영한 제안이면 최초 승인 결과를 반환합니다. 여행 Revision이 바뀌었거나 최신 운영정보가 제안된 시간과 충돌하면 409를 반환합니다.

정상 승인에서는 기존 방문 ID와 현재 메모를 보존하고, 새 방문을 추가하고, 제안에서 빠진 방문을 제거합니다. 일정 목록, 여행 Revision, 제안 상태와 승인 시각을 한 트랜잭션에서 변경합니다. 실제 일정은 방문 날짜와 순서를 저장하며, 제안의 시각은 미리보기와 승인 검증에 사용합니다.

#### 운영정보 문자열 검증 범위

`AttractionVisitValidator`는 관광지 ID와 방문 일자, 시작·종료 시각을 받아 MySQL에 저장된 `OperatingInfo`로 판정합니다. 제안 생성과 승인에서 동일하게 호출할 수 있습니다. `AVAILABLE`만 확정 시간대에 넣을 수 있습니다.

2026년 12월 22일 운영 DB 백업에서 `09:00~18:00`, `상시 개방`, `매주 월요일`, `10:00~18:00 (휴게시간 12:00~13:00)` 같은 형식을 확인했습니다. 점포별 운영시간, 숙박 체크인·체크아웃 및 공휴일 대체 휴무도 함께 존재했습니다.

| 항목 | 검증 범위 |
| --- | --- |
| 방문 시간 | 해당 날짜의 시작 시각이 종료 시각보다 빨라야 합니다. |
| 영업시간 | 단일 시간 범위, 구분자가 있는 복수 범위, 요일별 줄, 평일·주말, 24시간 운영을 읽습니다. 방문 전체가 하나의 범위에 들어가야 합니다. |
| 휴무일 | 연중무휴, 반복 요일·요일 범위 및 매년 같은 월·일을 읽습니다. |
| 휴게시간 | 본문에 붙은 휴게시간과 브레이크타임, 별도 줄로 기재된 휴게시간을 읽습니다. 방문이 휴게 시작에 끝나거나 휴게 종료에 시작하면 충돌 없이 처리합니다. |
| 확인 필요 | 정보 누락, 공휴일·명절·매월 특정 주차, 계절별 운영, 자정을 넘는 영업시간, 체크인·체크아웃 및 입장 마감처럼 이 검증 범위에서 확정할 수 없는 형식에 적용합니다. |

OpenSearch는 정수·날짜에 범위 쿼리를 적용할 수 있다. 후보가 후처리에서 자주 탈락하면, 요일과 영업 구간을 정규화해 OpenSearch의 후보 필터로 추가할 수 있다. 운영시간 원문은 MySQL에서 유지하고 최종 검증에 사용한다. [OpenSearch 범위 쿼리](https://docs.opensearch.org/latest/query-dsl/term/range/)

```mermaid
sequenceDiagram
    actor User as 사용자
    participant API as Chat API / SSE
    participant DB as MySQL
    participant Worker as ChatWorker
    participant Search as OpenSearch
    participant LLM as Spring AI
    participant Trip as 일정 반영 서비스

    User->>API: 질문 전송
    API->>DB: 소유권 확인 후 질문 저장
    API-->>User: 202와 메시지 ID
    User->>API: SSE 구독
    Worker->>DB: 질문, 누적 요약, 최근 원문, 필요한 일정 조회
    Worker->>LLM: 질문의 의도와 조건 해석
    alt 필수 정보 부족
        Worker->>DB: 확인 질문 저장
        Worker->>API: 완료 이벤트
        API-->>User: 필요한 조건 확인
    else 장소 정보 또는 추천
        Worker->>Search: 장소 식별 또는 공통 후보 검색
        Worker->>DB: 저장된 장소와 최신 운영정보 조회
        Worker->>LLM: 관광지 근거 전달
        loop 답변 조각 수신
            LLM-->>Worker: 텍스트 조각
            Worker-->>API: partial 이벤트
            API-->>User: 답변 조각
        end
        Worker->>DB: 최종 답변 저장
        Worker-->>API: 완료 이벤트
        API-->>User: 답변과 장소 링크
    else 일정 제안
        Worker->>Search: 지역·유형 필터와 키워드·벡터로 후보 검색
        Search-->>Worker: 상위 관광지 ID
        Worker->>DB: 후보의 휴무일과 운영시간 조회
        DB-->>Worker: DB에 저장된 운영정보
        Worker->>LLM: 후보와 방문 가능한 영업 구간으로 제안 생성
        LLM-->>Worker: 장소 ID, 방문일, 방문 시작·종료 시간, 순서
        Worker->>Worker: 후보 ID, 여행 기간, 휴무일과 영업 구간 검증
        alt 배치 가능한 제안
            Worker->>DB: 검증된 제안과 답변 저장
            Worker-->>API: 완료 이벤트와 제안 ID
            API-->>User: 일정 미리보기
            opt 사용자가 반영 승인
                User->>Trip: 저장된 제안 ID로 승인
                Trip->>DB: 소유권, 일정 상태와 최신 운영정보 확인
                alt 운영시간과 일정 조건 충족
                    Trip->>DB: 일정 변경과 제안 반영 상태를 함께 커밋
                    Trip-->>User: 반영 결과
                else 휴무 또는 조건 변경
                    Trip-->>User: 재제안 안내
                end
            end
        else 휴무, 시간 충돌 또는 운영정보 확인 필요
            Worker->>DB: 배치할 수 없는 이유와 가능한 대안 저장
            Worker-->>API: 완료 이벤트
            API-->>User: 대안 또는 운영정보 확인 안내
        end
    end
```

승인 시 제안 생성 이후 일정이 바뀌었으면 재제안을 안내한다. 동일한 제안에 대한 재승인은 기존 반영 결과를 반환한다.

### 역할 분담과 구현 순서

| 순서 | 담당 | 구현 범위 | 완료 기준 |
|---|---|---|---|
| **0. 인터페이스 합의** | 전원 | 문서 키는 `attractionId`, 임베딩 입력은 소개글, 검색 요청은 검색 문장과 지역·유형 조건으로 합의한다. 임베딩 모델·버전·차원도 고정한다. | 배치, 검색, 챗봇을 독립적으로 개발할 수 있다. |
| **1. 임베딩 배치** | **원석 · 데이터/배치** | `attractionEmbeddingJob`과 챗봇용 벡터 인덱스를 만든다. 소개가 있는 장소를 ID 순서로 읽고, 소개글 임베딩을 묶어서 요청한 뒤 `attractionId`로 저장한다. | 로컬 샘플을 색인하고 같은 Job을 다시 실행해도 중복 문서가 생기지 않는다. |
| **2. 공통 관광지 검색** | **원석 · 검색·메타데이터 필터링** | 기존 키워드 검색과 벡터 검색 결과를 장소 ID로 합친다. OpenSearch의 지역·유형 메타데이터 필터를 담당하고, 상위 후보의 소개·운영정보는 MySQL에서 조회한다. | `공능` 같은 지명 오타와 `속초에서 비 오는 날 갈 곳` 같은 의미 검색을 각각 검증한다. |
| **3. 대화 맥락과 질문 해석** | **경한 · 챗봇** | 여행별 누적 요약, 최근 대화 원문, 필요한 일정 범위를 조회한다. 한 번의 LLM 호출로 의도·검색어·필수 조건·추가 질문 여부를 추출한다. | 긴 대화에도 이동 제약을 유지하고, `비 오면?`을 직전 일정과 연결해 해석한다. |
| **4. RAG와 SSE 연결** | **원석** | `ChatWorker → 공통 검색 → 근거를 포함한 답변 생성 → SSE`를 연결한다. 벡터 검색이 실패하면 키워드 후보를 사용하고, 후보가 없으면 검색 조건을 확인한다. | 후보에서 찾은 실제 장소만 추천하고, 재접속해도 최종 답변을 조회할 수 있다. |
| **5. 일정 제안과 승인 반영** | **경한 + 일정 담당** | 장소 ID·날짜·시간·순서를 생성하고 서버에서 DB 휴무일과 영업 구간을 검증한다. 미리보기와 승인 API를 추가하고, 승인 직전 DB 운영정보를 다시 확인한다. | 두 번 승인해도 한 번만 반영하고, 제안 이후 일정이 바뀌면 기존 제안의 적용을 막는다. |
| **6. 임베딩 자동 갱신** | **원석 · 데이터/배치** | 초기 적재 검증 후 신규·수정된 소개글을 처리하도록 배치를 예약한다. 삭제되거나 소개글이 제거된 장소의 벡터도 삭제한다. | 소개글을 수정하면 해당 장소만 다시 임베딩하고, 실패 후 재실행해도 완료 건을 반복 처리하지 않는다. |

0번 합의 후 원석은 임베딩 배치와 검색을 순서대로 만들고, 경한은 같은 기간에 가짜 후보 응답으로 대화 맥락과 질문 해석을 개발한다. 실제 연동은 공통 검색과 질문 해석을 검증한 뒤 진행한다.
