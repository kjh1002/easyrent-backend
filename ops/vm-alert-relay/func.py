"""OCI 알람 → 디스코드 중계 함수.

OCI 알림 토픽(easyrent-vm-alerts)이 알람 메시지를 이 함수로 보내면 디스코드 웹훅으로 전달한다.
VM 밖(OCI Functions)에서 돌기 때문에 VM 이 전부 죽어도 알림이 나간다.
웹훅 주소는 함수 설정값 DISCORD_WEBHOOK 로 받는다(코드·이미지에 넣지 않는다).
"""
import io
import json
import os
import urllib.request

from fdk import response

LABEL = {"OK_TO_FIRING": "🔴 발생", "REPEAT": "🔴 계속", "FIRING_TO_OK": "🟢 해소", "RESET": "⚪ 초기화"}


def render(raw):
    """알람 메시지(JSON)를 디스코드 문구로. JSON 이 아니면 받은 글자를 그대로 보낸다."""
    try:
        m = json.loads(raw)
    except ValueError:
        return "[이지렌트 VM 감시] " + raw
    if not isinstance(m, dict) or "title" not in m:
        return "[이지렌트 VM 감시] " + raw
    names = sorted(
        {
            d.get("resourceDisplayName")
            for a in m.get("alarmMetaData", [])
            for d in a.get("dimensions", [])
            if d.get("resourceDisplayName")
        }
    )
    lines = ["**[이지렌트 VM 감시] %s — %s**" % (LABEL.get(m.get("type"), m.get("type", "")), m["title"])]
    if names:
        lines.append("대상: " + ", ".join(names))
    if m.get("body"):
        lines.append(m["body"])
    if m.get("timestamp"):
        lines.append("시각(UTC): " + m["timestamp"])
    return "\n".join(lines)


def handler(ctx, data: io.BytesIO = None):
    text = render(data.getvalue().decode("utf-8", "replace") if data else "")
    req = urllib.request.Request(
        os.environ["DISCORD_WEBHOOK"],
        data=json.dumps({"content": text[:1900]}).encode(),
        headers={"Content-Type": "application/json", "User-Agent": "easyrent-vm-alert-relay/1.0"},
    )
    urllib.request.urlopen(req, timeout=10).read()
    return response.Response(ctx, response_data="ok")


if __name__ == "__main__":  # 자체 점검: python3 func.py (fdk 없이는 render 만 따로 확인)
    sample = json.dumps({"title": "easyrent-vm-down", "type": "OK_TO_FIRING", "body": "본문",
                         "alarmMetaData": [{"dimensions": [{"resourceDisplayName": "easyrent-be1"}]}]})
    out = render(sample)
    assert "🔴 발생" in out and "easyrent-be1" in out and "본문" in out, out
    assert render("그냥 글자") == "[이지렌트 VM 감시] 그냥 글자"
    print("ok")
