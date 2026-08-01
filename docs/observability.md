# 관측성(Observability) 운영 문서

인프라 로그 수집과 메트릭 대시보드 구성. 앱 로그(`~/easyrent-spring/logs/*.jsonl`)는
[logging.md](./logging.md) 참고 — 이 문서는 **인프라 로그(nginx / MariaDB / journald)** 와
**메트릭(Prometheus / Grafana)** 을 다룬다.

## 0. 한눈에 보기

| 호스트 | 사설 IP | 이 문서가 추가한 것 |
| --- | --- | --- |
| easyrent-lb | 10.0.2.5 | nginx JSON 액세스 로그, logrotate, 로그 업로드 cron, Prometheus, Grafana, node_exporter, SSH 터널 3개 |
| easyrent-be1 | 10.0.1.251 | node_exporter, journald 영속화 |
| easyrent-be2 | 10.0.1.147 | node_exporter, journald 영속화 |
| easyrent-db | 10.0.1.31 | MariaDB 슬로우/에러 로그, logrotate, 로그 업로드 cron, node_exporter, mysqld_exporter, redis_exporter |

---

## 1. 인프라 로그

### 1-1. nginx (easyrent-lb)

액세스 로그를 **JSON 한 줄** 형식으로 바꾸고 호스트 볼륨에 영속화했다.

| 항목 | 값 |
| --- | --- |
| 설정 | `~/easyrent-lb/nginx/conf.d/01-logging.conf` (`log_format easyrent_json`) |
| 액세스 로그 | `~/easyrent-lb/nginx/logs/access.json.log` |
| 에러 로그 | `~/easyrent-lb/nginx/logs/error.log` |
| 컨테이너 경로 | `/var/log/nginx_persist` (compose 볼륨) |
| 로테이션 | `/etc/logrotate.d/easyrent-nginx` — 일별, 90일, gzip, **copytruncate** |
| 컨테이너 stdout | `logging: json-file, max-size 100m, max-file 3` |

필드: `time, remote_addr, method, uri, status, body_bytes, request_time, upstream_addr,
upstream_status, upstream_response_time, http_referer, user_agent, x_forwarded_for`

> **개인정보**: URI 는 `$uri` 를 쓴다 — **쿼리스트링이 빠진다**. `$request` 는 쿼리까지 통째로
> 남기므로 절대 쓰지 말 것. 단 `http_referer` 는 다른 페이지의 쿼리스트링을 포함할 수 있다
> (요구사항에 포함되어 넣었음). 민감하다면 이 필드를 빼는 것을 검토할 것.

`copytruncate` 를 쓰는 이유: nginx 는 컨테이너 안에서 돌아 호스트 logrotate 가 시그널을
못 보낸다. 복사 후 원본을 잘라내므로 **nginx 재시작/reload 없이** 로테이션된다.

기본 nginx.conf 의 stdout 액세스 로그는 그대로 살아 있어 `docker logs nginx` 도 계속 쓸 수 있다.

### 1-2. MariaDB (easyrent-db)

| 항목 | 값 |
| --- | --- |
| 설정 | `~/easyrent-db/mariadb/conf.d/99-easyrent-logging.cnf` → 컨테이너 `/etc/mysql/conf.d/` |
| 슬로우 로그 | `~/easyrent-db/mariadb/logs/slow.log` (`long_query_time=1`, `log_output=FILE`) |
| 에러 로그 | `~/easyrent-db/mariadb/logs/error.log` |
| 로테이션 | `/etc/logrotate.d/easyrent-mariadb` — 일별, 90일, gzip, rename + `FLUSH` |
| 로테이션 훅 | `/usr/local/bin/easyrent-mariadb-flush-logs.sh` |

- **`general_log` 은 OFF 로 명시**했다. 켜면 모든 쿼리(전화번호·계좌 등 포함)가 기록되고
  성능도 떨어진다. 절대 켜지 말 것.
- 로그는 **데이터 볼륨(`easyrent-db_mariadb-data`) 밖**의 별도 호스트 디렉터리에 쓴다.
  데이터 볼륨은 건드리지 않았다.
- 로테이션은 copytruncate 가 아니라 rename 후 `FLUSH SLOW LOGS; FLUSH ERROR LOGS;` 로
  mysqld 가 새 파일을 열게 한다(재시작 불필요). 비밀번호는 컨테이너 환경변수에서만 읽고
  스크립트/로그에 남기지 않는다.

### 1-3. journald (전 호스트)

`/etc/systemd/journald.conf` 에 `Storage=persistent`, `SystemMaxUse=1G` 설정.
원본은 같은 디렉터리에 `journald.conf.bak` 으로 백업되어 있다.

재부팅해도 이전 로그가 남고, 저널이 디스크를 무한정 먹지 않는다(기본값은 디스크의 10%).

### 1-4. 오프박스 업로드 (OCI Object Storage)

버킷 `easyrent-service-logs` (버저닝 ON) 로 **매일 00:20(호스트 로컬시간)** 전날 로그를 올린다.

| 항목 | 경로 |
| --- | --- |
| 스크립트 | `/usr/local/bin/easyrent-logship.sh` (lb, db 동일) |
| 설정 | `/etc/easyrent-logship.conf` (호스트별 `HOST_TAG` + 파일↔키 매핑) |
| cron | `/etc/cron.d/easyrent-logship` — `20 0 * * * root` |
| 실행 로그 | `/var/log/easyrent-logship.log` |
| OCI CLI | `/home/ubuntu/.ocienv/bin/oci` (venv, `pip install oci-cli`) |
| OCI 설정 | `/home/ubuntu/.oci/config` (chmod 600, owner ubuntu) |
| OCI 키 | `/home/ubuntu/.oci/easyrent-api.pem` (chmod 600, owner ubuntu) |

오브젝트 키 형식:

```
logs/lb/nginx/{yyyy}/{MM}/access-{yyyy-MM-dd}.log.gz
logs/lb/nginx/{yyyy}/{MM}/error-{yyyy-MM-dd}.log.gz
logs/db/mariadb/{yyyy}/{MM}/slow-{yyyy-MM-dd}.log.gz
logs/db/mariadb/{yyyy}/{MM}/error-{yyyy-MM-dd}.log.gz
logs/{host}/system/{yyyy}/{MM}/journal-{yyyy-MM-dd}.log.gz
```

원칙:

- **로컬 로그 파일은 절대 삭제·수정하지 않는다.** 업로드가 실패해도 로컬은 그대로 남고,
  로컬 보관 회수는 logrotate(90일)가 담당한다.
- logrotate 는 `dateyesterday` 를 써서 파일명 날짜 = 내용 날짜가 일치한다.
  그래서 cron 이 `access.json.log-{어제}.gz` 를 결정적으로 집어 올릴 수 있다.
- 키 파일은 레포·로그 어디에도 남기지 않는다.

수동 실행(특정 날짜 재업로드):

```bash
sudo /usr/local/bin/easyrent-logship.sh 2026-08-01
sudo tail -20 /var/log/easyrent-logship.log
```

#### OCI CLI 설치 절차 (신규 호스트에 추가할 때)

```bash
sudo apt-get install -y python3-venv
python3 -m venv /home/ubuntu/.ocienv
/home/ubuntu/.ocienv/bin/pip install --upgrade pip
/home/ubuntu/.ocienv/bin/pip install oci-cli

mkdir -p /home/ubuntu/.oci && chmod 700 /home/ubuntu/.oci
# API 개인키(.pem)를 /home/ubuntu/.oci/easyrent-api.pem 으로 배치
chmod 600 /home/ubuntu/.oci/easyrent-api.pem
cat > /home/ubuntu/.oci/config <<'EOF'
[DEFAULT]
user=<user OCID>
fingerprint=<fingerprint>
tenancy=<tenancy OCID>
region=ap-chuncheon-1
key_file=/home/ubuntu/.oci/easyrent-api.pem
EOF
chmod 600 /home/ubuntu/.oci/config

# 확인
OCI_CLI_CONFIG_FILE=/home/ubuntu/.oci/config \
  /home/ubuntu/.ocienv/bin/oci os object list -bn easyrent-service-logs
```

> **개선 권장**: 현재 lb·db 는 백엔드 앱과 **같은 OCI API 키**를 재사용한다.
> 로그 적재 전용 사용자 + 해당 버킷 쓰기 권한만 가진 키로 분리하거나,
> 인스턴스 프린시펄(동적 그룹 + 정책)로 바꾸면 키 파일 자체가 필요 없어진다.
> 인스턴스 프린시펄은 인증까지는 되지만 현재 버킷 권한 정책이 없어 실패한다.

---

## 2. 메트릭 / 대시보드

### 2-1. Spring Boot Actuator

`build.gradle` 에 `spring-boot-starter-actuator` + `micrometer-registry-prometheus` 추가.

- 노출 엔드포인트: **`health`, `prometheus`, `info` 만**.
  `management.endpoints.access.default=none` 으로 나머지는 전부 차단.
- `health` 는 `show-details=never` — DB URL·디스크 경로가 새지 않는다.
- 공통 태그: `application=easyrent`, `node=${LOG_NODE_NAME}` (be1/be2 구분).
- `http.server.requests` 히스토그램 활성화 → p50/p95/p99 계산.

**접근 제어는 3중이다.**

1. **nginx** — 모든 server 블록에서 `location ^~ /actuator { return 404; }`.
   인터넷에서는 어떤 도메인으로도 액추에이터에 닿을 수 없다.
2. **Spring Security** — 소켓 상대 IP 가 `10.0.0.0/8` 일 때만 허용
   (`management.access.allowed-cidr` 로 조정 가능).
3. **X-Forwarded-For 차단** — nginx 는 프록시하는 모든 요청에 XFF 를 붙인다.
   LB 자신도 사설 IP(10.0.2.5)라 IP 검사만으로는 "인터넷 → nginx → 앱" 경유 요청을 못 거른다.
   그래서 XFF 헤더가 있으면 거부한다. Prometheus 직접 스크레이프는 XFF 를 안 붙인다.

> ⚠ 이 백엔드 변경은 브랜치 `feat/observability` 에 **커밋만 되어 있고 push/배포 전**이다.
> 배포 전까지 Prometheus 의 `spring` 잡은 401 로 DOWN 표시된다.

### 2-2. 네트워크 제약과 SSH 터널

OCI NSG 가 **lb → be/db 사이에 22 와 8080 만** 허용한다(9100/9104/9121 은 차단).
그래서 익스포터는 각 호스트의 **127.0.0.1 에만 바인드**하고, lb 에서 SSH 터널로 스크레이프한다.

| systemd 유닛 | 터널 |
| --- | --- |
| `easyrent-tunnel-be1` | `127.0.0.1:19100` → be1 `127.0.0.1:9100` |
| `easyrent-tunnel-be2` | `127.0.0.1:29100` → be2 `127.0.0.1:9100` |
| `easyrent-tunnel-db` | `127.0.0.1:39100/39104/39121` → db `9100/9104/9121` |

- 전용 키: lb `/home/ubuntu/.ssh/monitoring_ed25519`
- be1/be2/db 의 `~/.ssh/authorized_keys` 에 **제한 옵션**으로 등록:
  `no-agent-forwarding,no-x11-forwarding,no-pty,no-user-rc,permitopen="127.0.0.1:<port>",command="/bin/false"`
  → 이 키로는 **쉘을 못 얻고**, 지정된 포트 외 포워딩도 못 한다.
- `Restart=always` + `ServerAliveInterval=15` 로 끊기면 자동 재연결.

> NSG 에 lb→be/db 9100/9104/9121 인그레스를 열면 터널 없이 직접 스크레이프하도록
> 단순화할 수 있다. 그 경우 익스포터 바인드 주소를 사설 IP 로 바꿔야 한다.

### 2-3. Prometheus / Grafana (easyrent-lb)

| 항목 | 값 |
| --- | --- |
| compose | `~/easyrent-monitoring/docker-compose.yml` |
| Prometheus | `prom/prometheus:v2.55.1`, **127.0.0.1:9090**, 보관 30일, `mem_limit 512m` |
| Grafana | `grafana/grafana:11.3.1`, **127.0.0.1:3000**, `mem_limit 512m` |
| 스크레이프 설정 | `~/easyrent-monitoring/prometheus/prometheus.yml` (15초 간격) |
| 대시보드 | `~/easyrent-monitoring/grafana/dashboards/*.json` (프로비저닝) |
| 데이터소스 | `~/easyrent-monitoring/grafana/provisioning/datasources/prometheus.yml` |
| Grafana 비밀 | `~/easyrent-monitoring/secrets/grafana.env` (chmod 600) |

**둘 다 127.0.0.1 에만 바인드한다 — 공인 인터넷에 노출되지 않는다.**
호스트 iptables 도 22 외 인바운드를 REJECT 한다.

#### 접속 방법 (SSH 터널)

```bash
# 로컬 PC 에서
ssh -N -L 3000:127.0.0.1:3000 -L 9090:127.0.0.1:9090 easyrent-lb

# 브라우저
#   Grafana    → http://localhost:3000
#   Prometheus → http://localhost:9090
```

Grafana 초기 계정은 `admin` / **비밀번호는 설정 필요** —
값은 lb 의 `~/easyrent-monitoring/secrets/grafana.env` 에만 있다(문서에 적지 않는다).
**최초 로그인 후 반드시 변경할 것.**

#### 익스포터

| 익스포터 | 위치 | 바인드 |
| --- | --- | --- |
| node_exporter | lb, be1, be2, db | `127.0.0.1:9100` |
| mysqld_exporter | db | `127.0.0.1:9104` |
| redis_exporter | db | `127.0.0.1:9121` |

mysqld_exporter 는 **모니터링 전용 계정** `easyrent_monitor@10.0.%.%` 를 쓴다.
권한은 `PROCESS`, `BINLOG MONITOR`(= REPLICATION CLIENT), `SELECT on performance_schema` 뿐이라
서비스 데이터는 읽지 못한다. `MAX_USER_CONNECTIONS 3`.
자격증명은 `~/easyrent-monitoring/secrets/mysqld-exporter.my.cnf` (chmod 600).
기존 앱 계정은 재사용하지 않았다.

### 2-4. 대시보드

Grafana 폴더 `easyrent` 아래 3개:

| UID | 제목 | 내용 |
| --- | --- | --- |
| `easyrent-app` | 애플리케이션 | RPS, p50/p95/p99, 4xx/5xx 에러율, 상태코드별 요청량, JVM 힙·힙 사용률, GC 시간·횟수, 스레드, HikariCP 사용률·상세 |
| `easyrent-hosts` | 호스트 | CPU·메모리·디스크 사용률, 디스크 여유, 메모리 사용량, load1, 네트워크 수신/송신, 디스크 I/O, 익스포터 up |
| `easyrent-datastores` | MariaDB / Redis | 커넥션 수·사용률, 슬로우쿼리 누적/발생률, 쿼리 처리량, InnoDB 버퍼풀, 트래픽, Redis 메모리·클라이언트·처리량·키 |

대시보드 JSON 은 파일 프로비저닝(30초마다 재읽기)이라, 파일을 고치면 자동 반영된다.

---

## 3. 개인정보 보호 원칙

- nginx 액세스 로그: `$uri` 만(쿼리스트링 제외). `$request` 금지.
- 앱 액세스 로그: 경로만, 쿼리·바디 미기록 (`RequestLoggingFilter`).
- 메트릭 라벨: URI 는 템플릿 경로(`/api/v1/users/{id}`)라 식별자가 안 들어간다.
  **사용자 식별자를 메트릭 태그로 추가하지 말 것** — 카디널리티 폭발 + 개인정보.
- MariaDB `general_log` 금지. 슬로우 로그에는 쿼리문이 남으므로 접근 권한을 좁게 유지할 것.

---

## 4. 문제 해결

```bash
# 터널 상태
systemctl status easyrent-tunnel-be1 easyrent-tunnel-be2 easyrent-tunnel-db
sudo journalctl -u easyrent-tunnel-db -n 50

# Prometheus 타깃 상태
curl -s "http://127.0.0.1:9090/api/v1/targets?state=any" | python3 -m json.tool | grep -E 'health|instance'

# 익스포터 직접 확인 (lb 에서, 터널 경유)
curl -s http://127.0.0.1:19100/metrics | head      # be1 node
curl -s http://127.0.0.1:39104/metrics | grep mysql_up
curl -s http://127.0.0.1:39121/metrics | grep redis_up

# 로그 업로드 결과
sudo tail -50 /var/log/easyrent-logship.log

# nginx 설정 검증 (적용 전 반드시)
docker exec nginx nginx -t

# MariaDB 로그 설정 확인
docker exec mariadb sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" -e "SHOW VARIABLES LIKE \"%slow%\""'
```

### 롤백

변경 전 원본은 전부 백업되어 있다.

| 대상 | 백업 |
| --- | --- |
| lb nginx conf.d + compose | `~/easyrent-lb/_backup-<timestamp>/` |
| db compose | `~/easyrent-db/_backup-<timestamp>/` |
| journald.conf (전 호스트) | `/etc/systemd/journald.conf.bak` |

모니터링 스택만 내리려면 `cd ~/easyrent-monitoring && docker compose down`
(로그 수집과 무관하며, 앱/nginx/DB 에 영향 없음).
