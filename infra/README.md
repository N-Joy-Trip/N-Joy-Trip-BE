# N-Joy-Trip 운영 인프라

2026-12-11 기준, AWS 계정 `219336314323`의 서울 리전에 구축했다. 약 3주 운영 후 정리할 예정이다.

| 영역 | 구성 |
|---|---|
| DNS·HTTPS | Cloudflare DNS, ACM 인증서 |
| 웹 | 비공개 S3 버킷, CloudFront, `https://njoytrip.org` |
| API | 공개 HTTPS ALB, 사설 `t4g.small` EC2의 Docker, `https://api.njoytrip.org` |
| 데이터 | 사설 RDS MySQL 8.4, 사설 Valkey 8.0 |
| 운영 접근 | SSM, EC2 공인 IP·SSH 포트 없음 |
| 외부 통신 | 단일 NAT Gateway |
| 자동 배포 | GitHub `main` 푸시 → OIDC → ECR/SSM 또는 S3/CloudFront |

## CloudFormation

| 스택 | 템플릿 | 용도 |
|---|---|---|
| `njoytrip-network` | [network.yaml](network.yaml) | VPC, 서브넷, NAT, 보안 그룹 |
| `njoytrip-storage` | [storage.yaml](storage.yaml) | S3, CloudFront |
| `njoytrip-data` | [data.yaml](data.yaml) | RDS, Valkey |
| `njoytrip-app` | [app.yaml](app.yaml) | EC2, ALB, ECR |
| `njoytrip-ci` | [ci.yaml](ci.yaml) | GitHub OIDC 역할, SSM 배포 문서 |

구글 OAuth 클라이언트 ID·시크릿과 JWT 키는 SSM Parameter Store의 `/njoytrip/prod/`에 저장한다. RDS 암호는 RDS가 관리하는 Secrets Manager 보안 암호를 사용한다. EC2에서 [deploy_backend.py](deploy_backend.py)로 초기 컨테이너를 배포했고, 이후에는 GitHub Actions가 배포한다.

`dev`에서 `main`으로 PR을 병합하면 해당 저장소의 `main` 푸시 워크플로가 실행된다. `main`에 직접 푸시해도 같은 워크플로가 실행되므로 릴리스 절차는 PR 중심으로 운영한다.

## 확인

```bash
curl -fsS https://njoytrip.org/
curl -fsS https://api.njoytrip.org/actuator/health
aws elbv2 describe-target-health --region ap-northeast-2 \
  --target-group-arn arn:aws:elasticloadbalancing:ap-northeast-2:219336314323:targetgroup/njoytrip-backend/01532f0039622eb4
```

## 3주 운영 후 정리

2027-01-01 무렵 비용을 확인하고, 사용자 데이터 백업이 끝났는지 확인한 뒤 아래 순서로 스택을 삭제한다. 이 명령은 실제 리소스를 제거하므로 실행 전에 각 스택과 데이터 보존 여부를 확인한다.

1. GitHub Actions 배포를 중지한다.
2. `njoytrip-ci`, `njoytrip-app`, `njoytrip-data`, `njoytrip-storage`, `njoytrip-network` 순서로 삭제한다.
3. RDS 최종 스냅샷과 `Retain` 설정된 S3 버킷은 별도로 남는다. 필요 없으면 확인 후 삭제한다.
4. Cloudflare의 `@`, `www`, `media`, `api` 및 ACM 검증 레코드를 정리한다.
5. SSM Parameter Store의 `/njoytrip/prod/` 값과 ACM 인증서를 정리한다.

NAT, ALB, EC2, RDS, Valkey, 공인 IPv4, 저장 공간, 전송량은 가동 시간과 사용량에 따라 과금된다. 3주 예상 비용은 당초 10만 원을 넘을 수 있음을 확인하고 운영을 진행했다.
