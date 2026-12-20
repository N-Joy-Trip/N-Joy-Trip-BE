# 인증과 온보딩 설계

```mermaid
sequenceDiagram
    participant Web as 브라우저
    participant Handler as GoogleLoginSuccessHandler
    participant API as MemberApi / TokenApi
    participant Service as TokenModifyService
    participant DB as MySQL
    participant Redis

    Note over Web,Handler: Google OIDC 인증 완료 후
    Web->>Handler: 로그인 콜백
    Handler->>DB: Google subject로 회원 조회
    alt 신규 또는 온보딩 대기
        Handler->>Redis: Google subject를 온보딩 세션에 보관
        Handler-->>Web: 온보딩 화면으로 리다이렉트
        Web->>API: 닉네임과 CSRF 토큰 제출
        API->>Service: 세션 subject로 온보딩 완료
        Service->>DB: 활성 회원 등록
        Service->>Redis: 리프레시 토큰 해시 저장
        API->>Redis: 온보딩 세션 무효화
        API-->>Web: 204 및 인증 쿠키 발급
    else 활성 회원
        Handler->>Service: 토큰 발급
        Service->>Redis: 리프레시 토큰 해시 저장
        Handler-->>Web: 인증 쿠키 설정 후 홈으로 리다이렉트
    else 비활성 회원
        Handler-->>Web: 로그인 오류로 리다이렉트
    end
    opt 토큰 재발급
        Web->>API: POST /api/auth/reissue
        API->>Service: 리프레시 토큰 검증 및 회전
        Service->>Redis: 현재 토큰 해시를 확인하고 새 해시로 교체
        API-->>Web: 새 인증 쿠키
    end
    opt 로그아웃
        Web->>API: POST /api/auth/logout
        API->>Service: 현재 토큰 폐기
        Service->>Redis: JTI 차단 및 리프레시 토큰 기록 삭제
        API-->>Web: 204 및 인증 쿠키 만료
    end
```

- **AUTH-01·02** 회원 식별 기준은 Google `sub`다. 온보딩 세션은 30분 동안 유지한다.
- **AUTH-03** 액세스 쿠키는 경로 `/`, 리프레시 쿠키는 `/api/auth`로 발급한다. 두 쿠키에 `HttpOnly`, `Secure`, `SameSite=Strict`를 설정한다. 필터는 활성 회원과 JTI 블랙리스트를 확인한다.
- **AUTH-04·05** 액세스 토큰은 30분, 리프레시 토큰은 14일로 설정한다. 재발급 시 Redis의 현재 해시를 조건부로 교체하고, 함께 검증된 이전 액세스 토큰을 남은 유효 시간 동안 차단한다. 로그아웃에서는 확인된 토큰의 JTI를 블랙리스트에 기록하고 해당 로그인 ID의 리프레시 토큰 기록을 삭제한다.

코드 · [GoogleLoginSuccessHandler.java](../../../src/main/java/com/njoytrip/adapter/security/oauth/GoogleLoginSuccessHandler.java) · [TokenModifyService.java](../../../src/main/java/com/njoytrip/application/auth/TokenModifyService.java) · [SecurityConfig.java](../../../src/main/java/com/njoytrip/config/SecurityConfig.java)
