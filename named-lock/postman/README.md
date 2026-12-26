# Step 05 · Postman과 MySQL 콘솔

## 준비

Java 21과 Docker를 사용한다. 서버가 이미 실행 중이면 같은 포트에 다시 띄울 필요가 없다. 기존 8080 앱과 구분해 실습용 서버를 8081로 실행하는 예시다.

```sh
docker compose up -d --wait
./gradlew bootRun --args='--server.port=8081'
```

- Postman에서 [컬렉션](step05.postman_collection.json)을 Import한다. 기본 포트 8080에서 새 코드를 실행하면 컬렉션의 `baseUrl`을 `http://127.0.0.1:8080`으로 바꾼다.
- A, B, C를 **서로 다른 탭**에 연다. Runner는 순차 실행하므로 이 실습에는 맞지 않는다. 요청 본문은 없다. Postman의 요청 제한 시간은 30초보다 길게 설정한다. 브라우저나 Postman에서 요청을 취소해도 서버의 대기는 계속될 수 있다.
- 같은 MySQL 서버에 연결된 콘솔에서 [조회 SQL](../mysql/observe-lock.sql)을 열어 둔다. 프로젝트 루트에서 아래 명령을 반복해도 된다.

```sh
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"' < mysql/observe-lock.sql
```

현재 실습 계정은 두 Performance Schema 테이블을 조회할 수 있다. 새 DB에서 1142 오류가 나면 해당 테이블을 조회할 수 있는 계정으로 모니터링한다. 앱 API는 이 권한을 사용하지 않는다.

## 대기 중 해제

1. A를 전송한다. `200 ACQUIRED`가 오면 SQL에 `GRANTED` 한 행이 보인다. `409 BUSY`면 E로 기존 소유자를 확인하고 처음 획득한 앱이나 DB 연결에서 먼저 정리한다.
2. B를 전송한다. **응답을 기다리는 동안** SQL을 조회하면 `GRANTED`와 `PENDING`이 한 행씩 나온다. E는 기존 소유자만 반환한다.
3. 30초가 지나기 전에 C를 전송한다. B가 `200 ACQUIRED`를 반환하면 SQL에서 아까 `PENDING`이던 ID가 `GRANTED`로 바뀌었는지 확인한다.
4. C를 한 번 더 전송한다. B의 락까지 해제되어 조회 결과가 0행이 된다.

## 대기 시간 초과

1. A 성공 후 D를 전송한다. 5초 동안 C를 누르지 않는다.
2. D가 `409 TIMEOUT`을 반환하면 SQL로 기존 소유자만 남았는지 확인한다.
3. C로 정리한다. 다음 실습을 위해 E에서 `locked: false`를 확인한다.

이 앱은 사용자별 소유권을 구분하지 않는다. 어느 탭에서든 C를 보내면 이 앱이 그 시점에 보관하는 세션의 락을 해제한다. 같은 DB의 다른 프로세스가 가진 락은 해제할 수 없다.

## 자동 검증

실습 락이 비어 있는 상태에서 `./gradlew test --tests '*NamedLockApiTest' --rerun-tasks`를 실행한다.
