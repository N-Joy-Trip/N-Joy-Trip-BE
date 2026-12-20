# 관광지 관리와 검색 명세

| ID | 완료 조건 |
|---|---|
| AT-01 | 방문자는 이름·유형으로 관광지를 검색하고 커서로 다음 페이지를 읽을 수 있다. |
| AT-02 | 방문자는 관광지 상세 정보와 연결된 기사 목록을 조회할 수 있다. |
| AT-03 | 관리자는 관광지와 기사 연결을 등록·변경·삭제할 수 있다. |
| AT-04 | 같은 `contentId`를 가진 관광지는 중복 등록할 수 없다. 관광지를 삭제하면 기사 연결이 함께 제거되고 기사 데이터는 보존된다. |
| AT-05 | 이름과 소개의 키워드로 관광지를 검색할 수 있다. 세 글자 이상 입력하면 장소명 전체와 앞부분의 한 글자 오타를 보정한다. 전체 이름과 세 글자 이상의 한글 주소 단어은 한글 자모 한 개 차이도 검색 후보에 포함한다. 두 글자 검색어는 주소 단어 앞부분의 한글 자모 한 개 차이까지 검색한다. 자동완성은 장소명·주소를 최대 6건 반환한다. |
| AT-06 | 지도 영역만 지정하면 화면 범위 안을 검색한다. 검색어도 지정하면 지도 중심에서 최소 5km 반경의 키워드 검색을 수행한다. 두 경우 모두 가까운 장소부터 반환한다. |
| AT-07 | 관리자 등록·수정·삭제와 소개 수집으로 변경된 검색 문서를 아웃박스로 반영한다. 목록 배치 후에는 전체 색인을 생성하고 검증한 뒤 별칭을 전환한다. |

| 경로 | 응답 |
|---|---|
| `GET /api/attractions` | `content`, `nextCursor`, `hasNext` |
| `GET /api/attractions/{attractionId}` | MySQL에 저장된 소개·운영정보와 연결 기사 |
| `POST /api/attractions` | `201 Created`와 생성된 관광지 |
| `PATCH /api/attractions/{attractionId}` | 변경된 관광지와 기사 |
| `DELETE /api/attractions/{attractionId}` | `204 No Content` |
| `GET /api/attractions/search` | 키워드·유형·지도 범위 검색. 문자열 `nextCursor`로 다음 페이지를 조회한다. |
| `GET /api/attractions/suggestions` | `q`가 두 글자 이상이면 장소명·주소 후보를 반환한다. 유형 필터를 함께 사용할 수 있다. |

지도 범위 검색에는 `north`, `south`, `east`, `west`, `latitude`, `longitude`를 모두 전달한다. 검색 결과는 기본 20건, 최대 40건이다. 검색 기능은 백엔드의 `ATTRACTION_SEARCH_ENABLED`, 프론트의 `VITE_ATTRACTION_SEARCH_ENABLED` 설정으로 활성화한다.
