# TourAPI 관광지 동기화 설계

```mermaid
sequenceDiagram
    participant Job as 관광지·기사 배치
    participant Sync as attractionSyncStep
    participant Tour as TourAPI
    participant DB as MySQL
    participant Index as 검색 색인

    Job->>Sync: 관광지 동기화 시작
    loop 전국 7개 유형
        Sync->>Tour: 페이지 단위 목록 조회
        Sync->>DB: contentId 기준 저장
    end
    loop 상세 미수집 장소, 회당 최대 20곳
        Sync->>Tour: 필요한 소개 및 운영정보 요청
        alt 정상 응답
            Sync->>DB: 누락 필드 보완, 수집 완료 시각 저장
        else 한도 초과 또는 호출 실패
            Sync-->>Job: 이번 회차의 상세 수집 종료
        end
    end
    opt 검색 기능 활성화
        Job->>DB: 관광지 목록 조회
        Job->>Index: 전체 재색인 후 별칭 전환
    end
    Job->>DB: 새 기사 적재 및 기존 기사 연결 갱신
```

- **SYNC-01~03** 기본 정보는 200건씩 저장한다. 기존 콘텐츠 ID의 내부 관광지 ID를 유지해 여행 일정과 기사 연결을 보존한다.
- **SYNC-04~06** 같은 Step에서 목록 저장을 마친 뒤 상세를 요청한다. 외부 호출이 끝난 뒤 짧은 트랜잭션으로 비어 있는 필드와 `detailsSyncedAt`을 기록한다. 소개가 새로 들어간 경우 검색 아웃박스에도 작업을 저장한다. 정상 응답의 빈 값은 재수집 대상에서 제외한다.
- 상세 요청이 실패하면 이번 회차의 상세 수집을 멈춘다. 목록 저장 결과는 유지되고 검색 재색인·기사 단계는 이어서 실행된다. 다음 회차에는 성공 시각이 없는 장소를 다시 조회한다.

코드 · [AttractionSyncStepConfig.java](../../../src/main/java/com/njoytrip/adapter/integration/batch/attraction/AttractionSyncStepConfig.java) · [AttractionDetailSync.java](../../../src/main/java/com/njoytrip/application/attraction/AttractionDetailSync.java) · [Flyway V12](../../../src/main/resources/db/migration/V12__store_attraction_details.sql)
