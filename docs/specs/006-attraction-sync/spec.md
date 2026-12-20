# TourAPI 관광지 동기화 명세

한국관광공사 TourAPI에서 전국 관광지, 문화시설, 축제·공연, 레포츠, 숙박, 쇼핑, 음식점을 동기화한다.

| ID | 동작 |
|---|---|
| SYNC-01 | API 목록을 유형별로 조회하고, 필수값이 확인된 장소를 200건 단위로 저장한다. |
| SYNC-02 | 같은 `contentId`는 내부 `attraction.id`를 유지하며 갱신한다. 새 ID는 추가한다. |
| SYNC-03 | 기존 여행 일정과 기사 연결은 내부 ID를 계속 참조한다. API 응답에 없는 항목의 자동 삭제는 별도 범위로 둔다. |
| SYNC-04 | 소개와 유형별 운영정보는 같은 동기화 Step에서 수집한다. 상세 API는 저장된 데이터를 읽으며, 기존 소개와 운영정보를 우선한다. |

## 실행 흐름

```mermaid
sequenceDiagram
    participant Job as IngestionJob
    participant Sync as AttractionSyncStep
    participant Tour as TourAPI
    participant DB as MySQL

    Job->>Sync: 전국 장소 동기화
    loop 장소 유형별 조회
        Sync->>Tour: 유형별 장소 목록 요청
        Tour-->>Sync: contentId, 이름, 위치, 이미지
        Sync->>DB: contentId 기준 추가 또는 갱신
    end
    loop 상세 미수집 장소
        Sync->>Tour: 소개 및 유형별 운영정보 요청
        Sync->>DB: 비어 있는 상세정보 저장
    end
    Sync-->>Job: 완료
    Job->>Job: 검색 전체 재색인, 기사 적재·재매칭
```

출처 · [한국관광공사 국문 관광정보 서비스](https://www.data.go.kr/data/15101578/openapi.do)
