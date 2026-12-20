# 시스템 아키텍처

Vue 웹에서 Spring Boot API를 호출한다. MySQL은 회원·여행·관광지·기사·채팅을 저장한다. Redis는 온보딩에 쓰는 세션, 리프레시 토큰 해시, 토큰 블랙리스트, Presigned URL 발급 정보를 관리한다. 이미지는 클라이언트에서 S3로 직접 업로드한다.

```mermaid
sequenceDiagram
    participant Web as Vue 웹
    participant API as Spring Boot API
    participant Google as Google OIDC
    participant Redis
    participant DB as MySQL
    participant S3
    participant Batch as 기사 수집 배치

    Web->>API: 구글 로그인 시작
    API-->>Web: Google 인증 화면으로 이동
    Web->>Google: 로그인
    Google-->>Web: 인증 콜백으로 이동
    Web->>API: 인증 콜백
    API->>DB: 회원 조회
    API->>Redis: 토큰 해시 또는 온보딩 세션 저장
    API-->>Web: 쿠키 설정 또는 온보딩 이동
    Web->>API: 관광지 조회 또는 채팅 질문 저장
    API->>DB: 조회 또는 변경 저장
    API-->>Web: HTTP 응답
    opt 이미지 업로드
        Web->>API: 서명 URL 요청
        API-->>Web: S3 PUT URL과 헤더
        Web->>S3: 이미지 전송
    end
    opt 기사 수집 배치
        Batch->>DB: 기사와 관광지 연결 저장
    end
```

채팅의 폴링·SSE와 기사 배치의 상세 흐름은 각 기능의 설계에 있다. 운영의 CloudFront, ALB, EC2, RDS, Valkey, GitHub Actions 구성은 [운영 인프라 문서](../../infra/README.md)를 참고한다.
