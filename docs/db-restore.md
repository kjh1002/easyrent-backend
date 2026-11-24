# DB 백업과 복구 절차

2026-11-24 복구 연습에서 실제로 실행한 순서를 기준으로 적었다.

## 백업 구성

| 항목 | 내용 |
|---|---|
| 전체 백업 | 매일 03:30, `easyrent-db` 서버의 `/usr/local/bin/easyrent-db-backup.sh` (cron: `/etc/cron.d/easyrent-db-backup`) |
| 서버 보관 | `/home/ubuntu/db-backup/easyrent-YYYY-MM-DD.sql.gz`, 7일, root만 읽기 가능 |
| 외부 보관 | OCI 버킷 `easyrent-db-backup`의 `db/YYYY/MM/easyrent-YYYY-MM-DD.sql.gz.enc` 와 `.key.enc` (암호화, 버전 보관 켜짐) |
| 변경 기록 | binlog, DB 데이터 볼륨의 `binlog.0000NN`, 14일 보관 |
| 복호화 키 | 외부 보관분은 개인키가 있어야 풀린다. 개인키는 서버에 없고 담당자가 따로 보관한다 |

백업 실패 시 슬랙으로 알림이 온다. 알림이 없더라도 월 1회 아래 "복구 연습"을 실행해 확인한다.

## 복구 연습 (운영 DB를 건드리지 않음)

`easyrent-db` 서버에서 실행한다. 네트워크가 끊긴 임시 DB에 올려 건수를 운영과 비교한다.

```bash
F=$(sudo ls /home/ubuntu/db-backup | grep '^easyrent-20' | tail -1)
docker run -d --name restore-drill --network none -e MARIADB_ROOT_PASSWORD=drill -e MARIADB_DATABASE=easyrent mariadb:10.11
sleep 20
sudo zcat /home/ubuntu/db-backup/$F | docker exec -i restore-drill mariadb -uroot -pdrill easyrent
docker exec restore-drill mariadb -uroot -pdrill easyrent -e "SELECT (SELECT COUNT(*) FROM users) users, (SELECT COUNT(*) FROM contracts) contracts, (SELECT COUNT(*) FROM payments) payments, (SELECT COUNT(*) FROM admin_logs) admin_logs"
docker rm -f restore-drill
```

2026-11-24 결과: 복구 7초, 테이블 31개, 회원·계약·결제 건수 운영과 일치.

## 외부 보관분 복호화

버킷에서 같은 날짜의 `.sql.gz.enc`, `.sql.gz.key.enc` 두 파일을 받은 뒤 개인키가 있는 컴퓨터에서 실행한다.

```bash
export SK=$(openssl pkeyutl -decrypt -inkey <개인키.pem> -pkeyopt rsa_padding_mode:oaep -in easyrent-YYYY-MM-DD.sql.gz.key.enc)
openssl enc -d -aes-256-cbc -pbkdf2 -iter 100000 -md sha256 -pass env:SK -in easyrent-YYYY-MM-DD.sql.gz.enc -out easyrent-YYYY-MM-DD.sql.gz
gzip -t easyrent-YYYY-MM-DD.sql.gz
```

## 실제 복구

1. 앱 서버 두 대의 spring 컨테이너를 멈춘다. 복구 중 새 데이터가 들어오면 안 된다.
2. 현재 상태를 한 번 더 백업한다: `sudo /usr/local/bin/easyrent-db-backup.sh`. 덮어쓰기 전에 파일을 다른 이름으로 복사해 둔다.
3. 백업을 올린다: `sudo zcat <백업 파일> | docker exec -i mariadb sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" easyrent'`
4. 백업 이후 변경분까지 되살리려면 아래 "특정 시점 복구"를 이어서 한다.
5. 건수를 확인하고 spring 컨테이너를 다시 띄운다.

DB 서버 자체를 잃었다면 새 서버에 `~/easyrent-db/docker-compose.yml`로 MariaDB를 띄운 뒤 외부 보관분을 복호화해 3번부터 진행한다. 이 경우 binlog도 함께 사라지므로 마지막 백업 시점까지만 복구된다.

## 특정 시점 복구

백업 파일 앞부분에 그 백업이 찍힌 binlog 위치가 적혀 있다.

```bash
sudo zcat <백업 파일> | grep -m1 'CHANGE MASTER'
```

그 위치부터 사고 직전 시각까지의 변경을 다시 적용한다.

```bash
docker exec mariadb sh -c 'mariadb-binlog --start-position=<위치> --stop-datetime="YYYY-MM-DD HH:MM:SS" /var/lib/mysql/binlog.0000NN | mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" easyrent'
```

이 단계는 아직 연습하지 않았다. 다음 복구 연습 때 임시 DB에서 함께 해 본다.

## 복구로 되살릴 수 없는 것

- 계좌번호는 `ENCRYPTION_KEY`로 암호화되어 있다. 이 키를 잃으면 DB를 복구해도 계좌번호를 풀 수 없다.
- Redis(로그인 잠금, 세션성 데이터)는 백업하지 않는다. 잃어도 재로그인으로 해결된다.
