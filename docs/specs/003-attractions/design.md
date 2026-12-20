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

- **AT-01·02** MySQL 목록은 ID 커서를 사용한다. 상세는 MySQL에서 저장된 소개·운영정보와 연결 기사를 읽는다.
- **AT-03·04** 내부 ID는 여행 일정과 기사 연결의 참조 키다. 외부 서비스 식별자 `contentId`는 선택 값이고 유니크 제약이 있다. 등록·변경 시 같은 요청에서 반복된 기사 URL을 한 번만 처리한다. 여러 관광지가 공유하는 기사는 `AttractionArticle`을 통해 연결한다.

코드 · [AttractionApi.java](../../../src/main/java/com/njoytrip/adapter/webapi/attraction/AttractionApi.java) · [AttractionModifyService.java](../../../src/main/java/com/njoytrip/application/attraction/AttractionModifyService.java) · [Flyway V4](../../../src/main/resources/db/migration/V4__create_attraction.sql) · [Flyway V5](../../../src/main/resources/db/migration/V5__create_article_and_attraction_article.sql)


## 지도 검색과 자동완성

```mermaid
sequenceDiagram
    actor User as 방문자
    participant Web as 지도 화면
    participant API as AttractionSearchApi
    participant Query as AttractionSearchQueryService
    participant Index as 검색 색인

    User->>Web: 장소명·주소 입력 또는 이 위치에서 검색
    Web->>API: suggestions 또는 search
    API->>Query: 검색어·유형·지도 범위 전달
    Query->>Index: `njoytrip-attractions` 별칭 검색
    Index-->>Query: 장소와 정렬 값
    Query-->>Web: 후보 또는 커서 목록
```

- **AT-05** 이름과 소개는 Nori로 분석한다. 검색어는 주소·유형명에도 매칭하고 이름 일치에 가중치를 준다. 자동완성은 별도의 이름·주소 필드를 검색한다.
- **AT-05** 장소명 오타 검색과 자동완성은 공백을 제거한 전체 이름과 이름 앞부분을 한 글자 차이까지 비교한다. 별도 색인 필드의 자음·모음·받침이 한 개만 다른 후보에는 더 높은 가중치를 준다. 주소에 포함된 한글 단어와 도로명도 한글 자모 한 개 차이까지 비교한다. 검색어가 여러 단어라면 각 단어가 일반 검색 조건이나 주소 오타 조건 중 하나를 만족해야 한다. 한글 주소 단어의 앞 두 글자를 별도로 색인해 두 글자 검색어의 자모 한 개 차이도 비교한다. 이름이나 주소 앞부분과 정확히 일치하는 후보를 우선한다. 새 필드는 전체 재색인으로 기존 장소에 적용한다.
- **AT-06** 검색어 없는 지도 조회에는 화면 경계를 적용한다. 검색어가 있으면 화면 크기를 반영한 거리 필터를 사용한다. 지도 검색은 거리, 일반 키워드 검색은 관련도를 우선하고 ID를 보조 정렬 키로 사용한다. 다음 페이지에는 마지막 결과의 정렬 값을 전달한다.

## 검색 색인 갱신

```mermaid
sequenceDiagram
    participant Write as 관광지 저장·상세 수집
    participant DB as MySQL
    participant Worker as 아웃박스 작업자
    participant Index as 검색 색인

    Write->>DB: 관광지 변경과 아웃박스 저장
    DB-->>Write: 같은 트랜잭션에서 커밋
    Worker->>DB: 반영할 작업과 현재 관광지 조회
    Worker->>Index: 문서 추가·변경 또는 삭제
    alt 반영 성공
        Worker->>DB: 아웃박스 작업 삭제
    else 검색 엔진 오류
        Worker->>DB: 실패 횟수와 다음 시도 시각 기록
    end
```

- **AT-07** 폴링 간격은 기본 1초다. 검색 엔진 호출에 실패하면 5초 뒤 다시 시도할 수 있다.
- 전국 목록 동기화 후 MySQL에서 색인을 새로 만들고 색인 건수를 확인한 뒤 별칭을 원자적으로 전환한다. 재색인 중 대기한 아웃박스는 전환 후 처리한다. [동기화 설계](../006-attraction-sync/design.md)
- 로컬은 Elasticsearch, 운영은 VPC 내부의 AWS OpenSearch를 사용한다. 운영 백엔드는 IAM 역할로 요청을 서명한다. [OpenSearch 구성](../../../infra/search.yaml)

코드 · [AttractionSearchApi.java](../../../src/main/java/com/njoytrip/adapter/webapi/attraction/AttractionSearchApi.java) · [ElasticsearchAttractionSearch.java](../../../src/main/java/com/njoytrip/adapter/integration/search/ElasticsearchAttractionSearch.java) · [AttractionSearchOutbox.java](../../../src/main/java/com/njoytrip/adapter/integration/search/AttractionSearchOutbox.java)
