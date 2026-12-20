# 관광지 관리와 검색 명세

| ID | 완료 조건 |
|---|---|
| AT-01 | 방문자는 이름·유형으로 관광지를 검색하고 커서로 다음 페이지를 읽을 수 있다. |
| AT-02 | 방문자는 관광지 상세 정보와 연결된 기사 목록을 조회할 수 있다. |
| AT-03 | 관리자는 관광지와 기사 연결을 등록·변경·삭제할 수 있다. |
| AT-04 | 같은 `contentId`를 가진 관광지는 중복 등록할 수 없다. 관광지를 삭제하면 기사 연결이 함께 제거되고 기사 데이터는 보존된다. |

| 경로 | 응답 |
|---|---|
| `GET /api/attractions` | `content`, `nextCursor`, `hasNext` |
| `GET /api/attractions/{attractionId}` | 관광지 상세와 연결 기사 |
| `POST /api/attractions` | `201 Created`와 생성된 관광지 |
| `PATCH /api/attractions/{attractionId}` | 변경된 관광지와 기사 |
| `DELETE /api/attractions/{attractionId}` | `204 No Content` |
