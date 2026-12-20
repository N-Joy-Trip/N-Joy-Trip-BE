# N-Joy-Trip 백엔드 문서

| 기능 | 명세 | 설계 | 검증 |
|---|---|---|---|
| 인증·온보딩 | [명세](specs/001-authentication/spec.md) | [설계](specs/001-authentication/design.md) | [검증](specs/001-authentication/verification.md) |
| 프로필·이미지 업로드 | [명세](specs/002-profile-image/spec.md) | [설계](specs/002-profile-image/design.md) | [검증](specs/002-profile-image/verification.md) |
| 관광지 관리·검색 | [명세](specs/003-attractions/spec.md) | [설계](specs/003-attractions/design.md) | [검증](specs/003-attractions/verification.md) |
| 여행기사 수집 | [명세](specs/004-article-ingestion/spec.md) | [설계](specs/004-article-ingestion/design.md) | [검증](specs/004-article-ingestion/verification.md) |
| 여행별 채팅 | [명세](specs/005-trip-chat/spec.md) | [설계](specs/005-trip-chat/design.md) | [검증](specs/005-trip-chat/verification.md) |
| TourAPI 관광지 동기화 | [명세](specs/006-attraction-sync/spec.md) | [설계](specs/006-attraction-sync/design.md) | [검증](specs/006-attraction-sync/verification.md) |

[시스템 아키텍처](architecture/system-overview.md) · [운영 인프라](../infra/README.md)

구현된 기능은 현재 소스와 테스트를 기준으로 작성했다. 각 명세의 요구사항 ID로 설계와 테스트를 연결한다. 기능을 바꿀 때는 명세의 완료 조건을 먼저 수정하고, 설계와 검증을 함께 갱신한다. 명세에 기록한 테스트는 Java 21에서 `./gradlew clean build`로 실행할 수 있다.

문서 작성 시점에 Java 21로 전체 빌드를 실행해 자동화 테스트 287개 통과를 확인했다. 외부 서비스 호출과 운영 환경 검증 범위는 각 검증 문서에 기록했다.
