# 프로필과 이미지 업로드 명세

| ID | 완료 조건 |
|---|---|
| IMG-01 | 활성 회원은 JPEG·PNG·WebP 이미지에 대해 최대 2 MiB까지 업로드 URL을 받을 수 있다. |
| IMG-02 | 프로필 이미지 업로드 URL은 활성 회원에게 발급한다. 관광지·기사 이미지 용도는 관리자에게만 발급한다. |
| IMG-03 | 발급 응답으로 받은 URL과 헤더를 사용해 클라이언트에서 S3에 직접 업로드할 수 있다. |
| IMG-04 | 로그인한 회원은 자신의 닉네임과 이미지 URL을 조회·수정할 수 있다. 닉네임을 유지하면서 이미지만 바꿀 수 있고, 이미지 URL이 없으면 기존 이미지를 유지한다. |

| 경로 | 동작 |
|---|---|
| `POST /api/file/presigned-keys` | `purpose`, `contentType`, `sizeBytes`를 받아 `objectKey`, `uploadUrl`, `headers` 반환 |
| `GET /api/members/me` | 내 프로필과 이미지 URL 조회 |
| `PATCH /api/members/me` | 프로필 수정, 성공 시 `204` |
