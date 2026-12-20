# TourAPI 관광지 동기화 명세

**상태** · 구현 전

한국관광공사 관광지 데이터를 기존 `Attraction`에 연결한다. 여행 일정과 기사 연결은 현재 내부 `attraction.id`를 참조한다.

| ID | 완료 조건 |
|---|---|
| SYNC-01 | 서울 한 지역을 대상으로 신규, 갱신, 일치, 확인 필요 건수를 분류한다. 비교 모드가 기존 DB를 변경하지 않는지 확인한다. |
| SYNC-02 | 동일 `contentId`로 갱신할 때 내부 ID를 유지한다. 같은 입력으로 다시 실행해도 관광지가 추가로 생성되지 않는다. |
| SYNC-03 | 외부 ID 없이 등록된 관광지나 목 데이터는 이름, 주소, 좌표로 후보를 찾는다. 동일 장소로 확인한 건만 외부 ID를 연결한다. |
| SYNC-04 | API 응답에서 누락되거나 매칭이 모호한 건은 확인 대상으로 기록한다. 자동 삭제의 기준은 별도 결정한다. |

## 예정 흐름

```mermaid
sequenceDiagram
    participant Operator as 운영자
    participant Sync as 관광지 동기화 작업
    participant Tour as TourAPI
    participant DB as MySQL

    Operator->>Sync: 지역별 비교 요청
    Sync->>Tour: 관광지 목록 조회
    Tour-->>Sync: 외부 관광지와 contentId
    Sync->>DB: 기존 관광지 조회
    Sync-->>Operator: 신규, 갱신, 확인 필요 목록
    opt 적용 요청
        Operator->>Sync: 확인한 변경 적용
        Sync->>DB: contentId 기준 반영, 기존 내부 ID 유지
    end
```

출처 · [한국관광공사 국문 관광정보 서비스](https://www.data.go.kr/data/15101578/openapi.do)
