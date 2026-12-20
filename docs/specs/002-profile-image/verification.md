# 프로필과 이미지 업로드 검증

| 요구사항 | 테스트 근거 |
|---|---|
| IMG-01 | [PresignedKeyTest](../../../src/test/java/com/njoytrip/application/fileupload/PresignedKeyTest.java)에서 허용되지 않는 형식과 파일 크기 제한을 검증한다. |
| IMG-02 | [PurposeTest](../../../src/test/java/com/njoytrip/application/fileupload/PurposeTest.java)와 [PresignedIssuerTest](../../../src/test/java/com/njoytrip/application/fileupload/provider/PresignedIssuerTest.java)에서 회원 상태와 용도별 권한을 검증한다. |
| IMG-03 | [FileUploadApiTest](../../../src/test/java/com/njoytrip/adapter/webapi/fileupload/FileUploadApiTest.java)에서 URL·키·헤더 응답을 확인한다. 운영 버킷의 CORS와 실제 업로드는 환경별로 별도 확인한다. |
| IMG-04 | [MemberUpdaterTest](../../../src/test/java/com/njoytrip/application/member/provider/MemberUpdaterTest.java)와 [MemberMapperTest](../../../src/test/java/com/njoytrip/adapter/webapi/member/dto/MemberMapperTest.java)에서 이미지 변경·유지와 응답 매핑을 확인한다. |
