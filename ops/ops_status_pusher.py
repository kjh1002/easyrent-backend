#!/usr/bin/env python3
"""이지렌트 서버 현황 수집기.

프로메테우스(이 서버 안에서만 열려 있음) 값을 요약해 15초마다 백엔드로 밀어 넣는다.
5분마다 OCI 외부 감시(알람·알림 토픽) 설정이 살아 있는지도 확인해 함께 보낸다.
"""
import json
import time
import urllib.parse
import urllib.request

PROM = "http://127.0.0.1:9090/api/v1/query"
BACKENDS = ["http://10.0.1.251:8080", "http://10.0.1.147:8080"]
INTERVAL = 15
WATCH_INTERVAL = 300
ALARMS = ["easyrent-vm-down", "easyrent-vm-silent"]
TOPIC = "easyrent-vm-alerts"


def prom(query):
    url = PROM + "?" + urllib.parse.urlencode({"query": query})
    with urllib.request.urlopen(url, timeout=5) as r:
        return json.load(r)["data"]["result"]


def by(query, label):
    """{라벨값: 숫자} — NaN 은 버린다."""
    out = {}
    for r in prom(query):
        v = float(r["value"][1])
        if v == v:
            out[r["metric"].get(label, "")] = round(v, 4)
    return out


def collect():
    targets = [
        {"job": r["metric"].get("job"), "instance": r["metric"].get("instance"), "up": r["value"][1] == "1"}
        for r in prom("up")
    ]
    app = {}
    for key, q in {
        "rps": "sum by(node)(rate(http_server_requests_seconds_count[5m]))",
        "err5m": 'sum by(node)(increase(http_server_requests_seconds_count{status=~"5.."}[5m]))',
        "latencyMs": "1000*sum by(node)(rate(http_server_requests_seconds_sum[5m]))/sum by(node)(rate(http_server_requests_seconds_count[5m]))",
        "heap": 'sum by(node)(jvm_memory_used_bytes{area="heap"})/sum by(node)(jvm_memory_max_bytes{area="heap"})',
        "uptimeSec": "max by(node)(process_uptime_seconds)",
        "dbConn": "sum by(node)(hikaricp_connections_active)",
    }.items():
        for node, v in by(q, "node").items():
            app.setdefault(node, {})[key] = v
    host = {}
    for key, q in {
        "cpu": '1-avg by(instance)(rate(node_cpu_seconds_total{mode="idle"}[5m]))',
        "mem": "1-node_memory_MemAvailable_bytes/node_memory_MemTotal_bytes",
        "disk": '1-node_filesystem_avail_bytes{mountpoint="/"}/node_filesystem_size_bytes{mountpoint="/"}',
    }.items():
        for inst, v in by(q, "instance").items():
            host.setdefault(inst, {})[key] = v
    return {
        "targets": targets,
        "app": app,
        "host": host,
        "mysql": {"connections": next(iter(by("mysql_global_status_threads_connected", "instance").values()), None)},
        "redis": {"clients": next(iter(by("redis_connected_clients", "instance").values()), None)},
    }


def check_watch():
    """OCI 알람이 존재하고 켜져 있는지, 알림을 받을 곳이 있는지."""
    import oci

    # 키 파일 없이 이 서버(인스턴스) 자격으로 조회한다. 권한은 정책 easyrent-instances 가 읽기만 허용.
    signer = oci.auth.signers.InstancePrincipalsSecurityTokenSigner()
    c, kw, t = {}, {"signer": signer}, signer.tenancy_id
    mon = oci.monitoring.MonitoringClient(c, **kw)
    alarms = {a.display_name: a for a in mon.list_alarms(t).data}
    states = {s.display_name: s.status for s in mon.list_alarms_status(t).data}
    problems, items = [], []
    for name in ALARMS:
        a = alarms.get(name)
        if a is None:
            problems.append(name + " 알람 없음")
            continue
        if not a.is_enabled:
            problems.append(name + " 알람 꺼짐")
        items.append({"name": name, "enabled": a.is_enabled, "state": states.get(name, "UNKNOWN")})
    topics = [x for x in oci.ons.NotificationControlPlaneClient(c, **kw).list_topics(t).data if x.name == TOPIC]
    active = 0
    if not topics:
        problems.append("알림 토픽 없음")
    else:
        subs = oci.ons.NotificationDataPlaneClient(c, **kw).list_subscriptions(t, topic_id=topics[0].topic_id).data
        active = sum(1 for s in subs if s.lifecycle_state == "ACTIVE")
        if active == 0:
            problems.append("알림 받을 곳이 등록되지 않음")
    return {"ok": not problems, "detail": ", ".join(problems), "alarms": items, "subscribers": active, "checkedAt": int(time.time())}


def push(body):
    data = json.dumps(body, ensure_ascii=False).encode()
    for base in BACKENDS:
        try:
            req = urllib.request.Request(base + "/internal/ops/status", data=data, headers={"Content-Type": "application/json"})
            urllib.request.urlopen(req, timeout=5).read()
            return True
        except Exception as e:  # 한 대가 죽어도 다른 한 대로 보낸다
            last = e
    print("push failed:", last, flush=True)
    return False


def main():
    watch, watch_at = None, 0
    while True:
        try:
            if time.time() - watch_at > WATCH_INTERVAL:
                watch_at = time.time()
                try:
                    watch = check_watch()
                except Exception as e:
                    watch = {"ok": False, "detail": "OCI 조회 실패: " + type(e).__name__, "checkedAt": int(time.time())}
            body = collect()
            body["ts"] = int(time.time())
            if watch:
                body["watch"] = watch
            push(body)
        except Exception as e:
            print("collect failed:", e, flush=True)
        time.sleep(INTERVAL)


if __name__ == "__main__":
    main()
