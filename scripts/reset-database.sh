#!/bin/bash
# Easyrent DB 초기화 스크립트
# DB를 완전히 비우고 애플리케이션 재시작 시 Hibernate가 스키마를 새로 생성합니다.

set -e

DB_USER="${DB_USERNAME:-root}"
DB_PASS="${DB_PASSWORD:-0000}"
DB_NAME="easyrent"

echo "=== Easyrent DB 초기화 ($DB_NAME) ==="

mysql -u "$DB_USER" -p"$DB_PASS" "$DB_NAME" < "$(dirname "$0")/drop-database.sql"

echo "테이블 삭제 완료. 애플리케이션을 재시작하면 Hibernate가 스키마를 새로 생성합니다."
