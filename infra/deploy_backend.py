"""Deploy the N-Joy-Trip backend image to the private EC2 instance through SSM."""

import json
import os
import subprocess
import tempfile

REGION = "ap-northeast-2"
IMAGE_TAG = os.environ.get("IMAGE_TAG", "20261211")


def aws(*args):
    return json.loads(subprocess.check_output(["aws", *args, "--region", REGION, "--output", "json"], text=True))


def outputs(stack):
    values = aws("cloudformation", "describe-stacks", "--stack-name", stack)["Stacks"][0]["Outputs"]
    return {item["OutputKey"]: item["OutputValue"] for item in values}


app = outputs("njoytrip-app")
data = outputs("njoytrip-data")
storage = outputs("njoytrip-storage")
image = f'{app["RepositoryUri"]}:{IMAGE_TAG}'
registry = app["RepositoryUri"].split("/")[0]

script = f'''set -eu
install -d -m 700 /opt/njoytrip
python3 - <<'PY'
import json
import os
import subprocess

def aws(*args):
    return json.loads(subprocess.check_output(['aws', *args, '--region', '{REGION}', '--output', 'json'], text=True))

def parameter(name):
    return aws('ssm', 'get-parameter', '--name', '/njoytrip/prod/' + name, '--with-decryption')['Parameter']['Value']

database = json.loads(aws('secretsmanager', 'get-secret-value', '--secret-id', '{data["DatabaseMasterSecretArn"]}')['SecretString'])
values = {{
    'SPRING_PROFILES_ACTIVE': 'prod',
    'DB_URL': 'jdbc:mysql://{data["DatabaseEndpoint"]}:3306/njoytrip?sslMode=REQUIRED',
    'DB_USERNAME': database['username'],
    'DB_PASSWORD': database['password'],
    'REDIS_HOST': '{data["CacheEndpoint"]}',
    'REDIS_PORT': '{data["CachePort"]}',
    'REDIS_PASSWORD': '',
    'GOOGLE_CLIENT_ID': parameter('google-client-id'),
    'GOOGLE_CLIENT_SECRET': parameter('google-client-secret'),
    'JWT_SECRET_KEY': parameter('jwt-secret-key'),
    'AWS_REGION': '{REGION}',
    'MEDIA_S3_BUCKET': '{storage["MediaBucketName"]}',
    'MEDIA_PUBLIC_BASE_URL': 'https://media.njoytrip.org',
    'AUTH_REDIRECT_HOME': 'https://njoytrip.org/',
    'AUTH_REDIRECT_ONBOARDING': 'https://njoytrip.org/onboarding',
    'AUTH_FRONTEND_ORIGIN': 'https://njoytrip.org',
}}
path = '/opt/njoytrip/backend.env'
with open(path + '.tmp', 'w') as file:
    for key, value in values.items():
        if '\\n' in value or '\\r' in value:
            raise ValueError('Environment value contains a newline')
        file.write(key + '=' + value + '\\n')
os.chmod(path + '.tmp', 0o600)
os.replace(path + '.tmp', path)
PY
aws ecr get-login-password --region {REGION} | docker login --username AWS --password-stdin {registry}
docker pull {image}
docker rm -f njoytrip-backend || true
docker run -d --name njoytrip-backend --restart unless-stopped --memory 1536m \
  --log-opt max-size=10m --log-opt max-file=3 \
  --env-file /opt/njoytrip/backend.env \
  -e JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=65.0 \
  -p 8080:8080 {image}
docker logout {registry}
'''

request = {
    "DocumentName": "AWS-RunShellScript",
    "InstanceIds": [app["InstanceId"]],
    "Parameters": {"commands": script.splitlines()},
    "Comment": f"Deploy N-Joy-Trip backend {IMAGE_TAG}",
}
fd, path = tempfile.mkstemp(prefix="njoytrip-ssm-", suffix=".json")
try:
    with os.fdopen(fd, "w") as file:
        json.dump(request, file)
    result = aws("ssm", "send-command", "--cli-input-json", "file://" + path)
finally:
    os.unlink(path)
print(result["Command"]["CommandId"])
