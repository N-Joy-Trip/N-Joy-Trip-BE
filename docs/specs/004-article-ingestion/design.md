# 여행기사 수집 설계

```mermaid
sequenceDiagram
    participant Timer as AttractionArticleScheduler
    participant Job as Spring Batch
    participant Client as TravelArticleClient
    participant KTO as 대한민국 구석구석
    participant Writer as AttractionArticleWriter
    participant DB as MySQL

    Timer->>Job: 실행 ID와 함께 Job 시작
    Job->>DB: 적재된 cotId와 관광지 목록 조회
    Job->>Client: 사이트맵의 기사 ID 조회
    Client->>KTO: 사이트맵 요청
    KTO-->>Client: 기사 URL 목록
    loop 적재되지 않은 기사
        Job->>Client: cotId로 기사 상세 요청
        Client->>KTO: 제목, 발행일, 장소 소제목 요청
        KTO-->>Client: 기사 상세
    end
    loop 청크 단위 저장
        Job->>Writer: 기사 묶음 전달
        Writer->>DB: cotId 또는 URL로 기사 확인 후 저장
        Writer->>DB: 이름이 일치하는 관광지와 연결
    end
```

- **ING-01·02** 기본 청크 크기는 20건이고 상세 요청 간격은 100ms다. 배치 메타데이터는 Flyway V7에서 생성한다.
- **ING-03·04** Flyway V8에서 `article.cot_id`의 유니크 제약을 추가한다. 관광지 매칭은 기사 제목과 소제목에 대한 이름 포함 검사다. 동명이거나 이름이 짧은 관광지는 자동 연결 대상에서 제외한다. 기존 `cotId` 건은 건너뛰므로 이미 수집한 기사의 변경을 주기적으로 갱신하는 기능은 후속 범위다.

코드 · [AttractionArticleBatchConfig.java](../../../src/main/java/com/njoytrip/adapter/integration/article/AttractionArticleBatchConfig.java) · [AttractionArticleWriter.java](../../../src/main/java/com/njoytrip/adapter/integration/article/AttractionArticleWriter.java) · [Flyway V8](../../../src/main/resources/db/migration/V8__add_article_cot_id.sql)
