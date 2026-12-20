# 관광지 관리와 검색 설계

```mermaid
sequenceDiagram
    participant User as 방문자 또는 관리자
    participant API as AttractionApi
    participant Read as AttractionQueryService
    participant Write as AttractionModifyService
    participant DB as MySQL

    alt 목록 또는 상세 조회
        User->>API: 이름, 유형, 커서 또는 관광지 ID
        API->>Read: 검색 또는 상세 조회
        Read->>DB: 관광지 조회
        opt 상세 조회
            Read->>DB: 연결된 기사 조회
        end
        API-->>User: 커서 목록 또는 상세 응답
    else 관리자 등록 또는 변경
        User->>API: 관광지 정보와 기사 목록 제출
        API->>Write: 관리자 권한 확인 후 변경 요청
        Write->>DB: 관광지와 기사 연결 저장
        API-->>User: 저장 결과
    else 관리자 삭제
        User->>API: 관광지 삭제
        API->>Write: 관리자 권한 확인 후 삭제 요청
        Write->>DB: 기사 연결과 관광지 삭제
        API-->>User: 204 No Content
    end
```

- **AT-01·02** 목록은 ID 커서 기준으로 요청 크기보다 하나 더 조회해 다음 페이지 여부를 판단한다. 상세에서는 관광지와 연결 기사를 읽는다.
- **AT-03·04** 내부 ID는 여행 일정과 기사 연결의 참조 키다. 외부 서비스 식별자 `contentId`는 선택 값이고 유니크 제약이 있다. 등록·변경 시 같은 요청에서 반복된 기사 URL을 한 번만 처리한다. 여러 관광지가 공유하는 기사는 `AttractionArticle`을 통해 연결한다.

코드 · [AttractionApi.java](../../../src/main/java/com/njoytrip/adapter/webapi/attraction/AttractionApi.java) · [AttractionModifyService.java](../../../src/main/java/com/njoytrip/application/attraction/AttractionModifyService.java) · [Flyway V4](../../../src/main/resources/db/migration/V4__create_attraction.sql) · [Flyway V5](../../../src/main/resources/db/migration/V5__create_article_and_attraction_article.sql)
