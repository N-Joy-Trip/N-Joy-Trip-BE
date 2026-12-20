"""Prepare or verify N-Joy-Trip's private OpenSearch domain."""

import argparse
from datetime import date
import json
from pathlib import Path
import subprocess
import tempfile
import time

STACK = "njoytrip-search"
NORI = "analysis-nori"
TEMPLATE = Path(__file__).resolve().parents[1] / "search.yaml"
READY = {"CREATE_COMPLETE", "UPDATE_COMPLETE", "UPDATE_ROLLBACK_COMPLETE"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--region", default="ap-northeast-2")
    parser.add_argument("--expires-on", type=date.fromisoformat,
                        help="Create or update the stack and install Nori. Omit to verify the current stack.")
    parser.add_argument("--configure-backend", action="store_true", help="Update search settings for the next backend deployment.")
    args = parser.parse_args()

    def aws(*command):
        result = subprocess.check_output(
            ["aws", *command, "--region", args.region, "--output", "json", "--no-cli-pager"], text=True
        )
        if result.strip():
            return json.loads(result)
        return None

    def stack(name):
        return aws("cloudformation", "describe-stacks", "--stack-name", name)["Stacks"][0]

    def outputs(name):
        return {item["OutputKey"]: item["OutputValue"] for item in stack(name)["Outputs"]}

    if args.expires_on:
        network = outputs("njoytrip-network")
        role = aws("cloudformation", "describe-stack-resource", "--stack-name", "njoytrip-app",
                   "--logical-resource-id", "InstanceRole")["StackResourceDetail"]["PhysicalResourceId"]
        role_arn = aws("iam", "get-role", "--role-name", role)["Role"]["Arn"]
        subprocess.run(
            ["aws", "cloudformation", "deploy", "--region", args.region, "--stack-name", STACK,
             "--template-file", str(TEMPLATE), "--no-fail-on-empty-changeset", "--parameter-overrides",
             f'VpcId={network["VpcId"]}', f'PrivateSubnetId={network["AppSubnetAId"]}',
             f'BackendSecurityGroupId={network["AppSecurityGroupId"]}', f"BackendRoleArn={role_arn}",
             f"ExpiresOn={args.expires_on}"],
            check=True,
        )

    search_stack = stack(STACK)
    if search_stack["StackStatus"] not in READY:
        raise SystemExit(f"OpenSearch stack is not ready: {search_stack['StackStatus']}")
    endpoint = next(item["OutputValue"] for item in search_stack["Outputs"] if item["OutputKey"] == "SearchEndpoint")
    prepare_nori(aws, install=bool(args.expires_on))
    verify_from_backend(aws, outputs("njoytrip-app")["InstanceId"], endpoint, args.region, args.configure_backend)


def prepare_nori(aws, install):
    def association_status():
        packages = aws("opensearch", "list-packages-for-domain", "--domain-name", STACK)["DomainPackageDetailsList"]
        return next((item["DomainPackageStatus"] for item in packages if item["PackageName"] == NORI), None)

    status = association_status()
    if status is None and install:
        version = aws("opensearch", "describe-domain", "--domain-name", STACK)["DomainStatus"]["EngineVersion"]
        packages = aws("opensearch", "describe-packages", "--filters", f"Name=PackageName,Value={NORI}")
        matching = [item for item in packages["PackageDetailsList"]
                    if item.get("EngineVersion") == version and item["PackageStatus"] == "AVAILABLE"]
        if len(matching) != 1:
            raise SystemExit(f"Expected one available Nori package for {version}, found {len(matching)}")
        result = aws("opensearch", "associate-package", "--domain-name", STACK,
                     "--package-id", matching[0]["PackageID"])
        status = result["DomainPackageDetails"]["DomainPackageStatus"]

    if install:
        for _ in range(80):
            if status == "ACTIVE" or status not in {"ASSOCIATING", "PENDING"}:
                break
            time.sleep(30)
            status = association_status()
    if status != "ACTIVE":
        raise SystemExit(f"Nori package is not active: {status or 'not associated'}")


def verify_from_backend(aws, instance, endpoint, region, configure):
    settings = {"endpoint": endpoint, "region": region, "configure": configure}
    command = "python3 - <<'PY'\nsettings = " + repr(settings) + "\n" + REMOTE + "\nPY"
    request = {"DocumentName": "AWS-RunShellScript", "InstanceIds": [instance],
               "Parameters": {"commands": ["set -eu", command]},
               "Comment": "Verify N-Joy-Trip OpenSearch and optionally configure backend"}
    with tempfile.NamedTemporaryFile(mode="w", suffix=".json") as payload:
        json.dump(request, payload)
        payload.flush()
        command_id = aws("ssm", "send-command", "--cli-input-json", f"file://{payload.name}")["Command"]["CommandId"]

    target = ("--command-id", command_id, "--instance-id", instance)
    try:
        aws("ssm", "wait", "command-executed", *target)
    except subprocess.CalledProcessError:
        result = aws("ssm", "get-command-invocation", *target)
        raise SystemExit(result["StandardErrorContent"] or f"SSM verification status: {result['Status']}") from None
    result = aws("ssm", "get-command-invocation", *target)
    print(result["StandardOutputContent"], end="")


REMOTE = r'''
import json
import os
from pathlib import Path
import subprocess
import tempfile


def request(method, path, body=None):
    args = [
        "curl", "--silent", "--show-error", "--max-time", "15", "--config", "-",
        "--aws-sigv4", "aws:amz:" + settings["region"] + ":es",
        "--request", method, "--write-out", "\n%{http_code}",
        "https://" + settings["endpoint"] + path,
    ]
    if body:
        args.extend(["--header", "Content-Type: application/json", "--data-binary", json.dumps(body)])
    response = subprocess.check_output(args, input=curl_config, text=True)
    text, status = response.rsplit("\n", 1)
    return int(status), json.loads(text)


credentials = json.loads(subprocess.check_output(
    ["aws", "configure", "export-credentials", "--format", "process"], text=True
))
curl_config = "user = " + json.dumps(credentials["AccessKeyId"] + ":" + credentials["SecretAccessKey"]) + "\n"
if credentials.get("SessionToken"):
    curl_config += "header = " + json.dumps("x-amz-security-token: " + credentials["SessionToken"]) + "\n"

status, analyzed = request("POST", "/_analyze", {"analyzer": "nori", "text": "서울숲 산책"})
if status != 200 or not analyzed.get("tokens"):
    raise SystemExit(f"OpenSearch Nori check failed: HTTP {status}")
status, _ = request("GET", "/_alias/njoytrip-attractions")
if status not in (200, 404):
    raise SystemExit(f"OpenSearch alias check failed: HTTP {status}")
print("Nori is ready; attraction alias:", "present" if status == 200 else "not created")

if settings["configure"]:
    settings_to_write = {
        "ATTRACTION_SEARCH_ENABLED": "true",
        "ATTRACTION_SEARCH_URL": "https://" + settings["endpoint"],
        "ATTRACTION_SEARCH_SIGNING_REGION": settings["region"],
        "ATTRACTION_SEARCH_REINDEX": "true" if status == 404 else "false",
    }
    path = Path("/opt/njoytrip/backend.env")
    lines = [line for line in path.read_text().splitlines() if line.partition("=")[0] not in settings_to_write]
    lines.extend(f"{key}={value}" for key, value in settings_to_write.items())
    with tempfile.NamedTemporaryFile(mode="w", dir=path.parent, delete=False) as file:
        file.write("\n".join(lines) + "\n")
    os.chmod(file.name, 0o600)
    os.replace(file.name, path)
    print("Backend search settings saved for the next deployment.")
'''

if __name__ == "__main__":
    main()
