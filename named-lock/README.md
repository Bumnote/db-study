# MySQL Named Lock 획득과 해제

Java 21과 Docker에서 다음 명령으로 실행한다.

```sh
docker compose up -d --wait
./gradlew bootRun
```

Postman에서 아래 주소로 요청 본문 없이 HTTP 메서드만 바꿔 호출한다.

```text
http://127.0.0.1:8080/api/locks/coupon
```

| 순서 | 메서드 | 동작 | HTTP 상태와 응답 본문 |
|---|---|---|---|
| 1 | POST | 락 획득 | `200 ACQUIRED` |
| 2 | POST | 다른 연결에서 같은 락 획득 시도 | `409 BUSY` |
| 3 | DELETE | 처음 획득한 연결에서 락 해제 | `200 RELEASED` |
| 4 | DELETE | 보유한 락 없이 다시 해제 시도 | `409 NOT_OWNED` |

[NamedLockController](src/main/java/com/laboratory/namedlock/controller/NamedLockController.java)는 POST마다 새 연결로 `GET_LOCK('coupon:7:member:42', 0)`을 실행한다. 성공하면 응답 후에도 그 연결을 보관한다. DELETE는 **보관한 연결에서** `RELEASE_LOCK('coupon:7:member:42')`을 실행한 뒤 연결을 닫는다. 해제 후에는 다시 POST로 획득할 수 있다.

별도 MySQL 세션에서 아래 쿼리로 확인한다. POST 성공 후에는 소유 연결 ID가, DELETE 성공 후에는 다른 요청이 다시 획득하지 않은 한 `NULL`이 나온다.

```sql
SELECT IS_USED_LOCK('coupon:7:member:42');
```

이 실습 앱은 요청자 구분 없이 하나의 락을 관리한다. 같은 앱에 접근할 수 있는 다른 클라이언트도 DELETE로 해제할 수 있다.
