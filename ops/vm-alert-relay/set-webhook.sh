#!/bin/bash
# 중계 함수(vm-alert-relay)에 디스코드 웹훅 주소를 넣고 시험 메시지를 한 건 보낸다.
# 웹훅 주소는 서버 1의 기존 설정(DISCORD_WEBHOOK_SYSTEM)을 그대로 쓰며 화면에 출력하지 않는다.
set -euo pipefail
ssh -o BatchMode=yes easyrent-be1 'grep -E "^DISCORD_WEBHOOK_SYSTEM=" ~/easyrent-spring/.env | cut -d= -f2-' |
  ssh -o BatchMode=yes easyrent-lb 'python3 -c "
import sys, oci
url = sys.stdin.readline().strip().strip(chr(34)).strip(chr(39))
if not url.startswith(\"https://\"):
    sys.exit(\"웹훅 값을 읽지 못했습니다\")
c = oci.config.from_file(); T = c[\"tenancy\"]
fm = oci.functions.FunctionsManagementClient(c)
app = [a for a in fm.list_applications(T).data if a.display_name == \"easyrent-ops\"][0]
fn = [f for f in fm.list_functions(app.id).data if f.display_name == \"vm-alert-relay\"][0]
fm.update_function(fn.id, oci.functions.models.UpdateFunctionDetails(config={\"DISCORD_WEBHOOK\": url}))
print(\"웹훅 설정 완료\")
inv = oci.functions.FunctionsInvokeClient(c, service_endpoint=fn.invoke_endpoint)
inv.base_client.timeout = (10, 120)
try:
    r = inv.invoke_function(fn.id, invoke_function_body=\"[시험] 이지렌트 VM 감시 중계 함수 연결 확인입니다. 조치할 것은 없습니다.\".encode())
    print(\"시험 호출:\", r.status, r.data.text[:100])
except Exception as e:
    print(\"시험 호출 실패:\", getattr(e, \"status\", \"\"), str(getattr(e, \"message\", e)).replace(url, \"<webhook>\")[:300])
"'
