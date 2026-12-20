# 프로필과 이미지 업로드 설계

```mermaid
sequenceDiagram
    participant Web as 클라이언트
    participant File as FileUploadApi
    participant Service as PresignedModifyService
    participant Redis
    participant S3
    participant Member as MemberApi
    participant DB as MySQL

    Web->>File: 업로드 용도, 형식, 크기 전달
    File->>Service: 로그인한 회원으로 발급 요청
    Service->>DB: 회원 활성 상태와 권한 확인
    Service->>Service: 파일 검증 및 S3 PUT URL 서명
    Service->>Redis: 업로드 발급 정보 저장
    File-->>Web: objectKey, uploadUrl, headers
    Web->>S3: 서명 URL로 이미지 PUT
    S3-->>Web: 업로드 결과
    Web->>Member: 닉네임과 공개 이미지 URL로 내 프로필 수정
    Member->>DB: 프로필 저장
    Member-->>Web: 204 No Content
```

- **IMG-01~03** `PresignedKey`에서 파일 형식과 크기를 검증한다. 서명 URL은 5분, Redis 발급 기록은 7분 동안 유지한다.
- **IMG-04** 프로필 수정은 이미지 URL을 받는다. 업로드 발급 시의 용도·권한 검사는 구현돼 있고, 프로필 저장 시 S3 객체 소유권이나 업로드 완료 여부를 확인하는 절차는 추가 설계 대상이다.

코드 · [PresignedModifyService.java](../../../src/main/java/com/njoytrip/application/fileupload/PresignedModifyService.java) · [S3PresignedUrlSigner.java](../../../src/main/java/com/njoytrip/adapter/integration/upload/S3PresignedUrlSigner.java) · [MemberApi.java](../../../src/main/java/com/njoytrip/adapter/webapi/member/MemberApi.java)
