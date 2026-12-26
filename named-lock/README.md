# MySQL Named Lock 획득

Java 21과 Docker에서 다음 명령으로 실행한다.

```sh
docker compose up -d --wait
./gradlew bootRun
```

Postman에서 아래 주소로 본문 없이 POST를 보낸다.

```text
http://127.0.0.1:8080/api/locks/coupon
```

| 순서 | 메서드 | 동작 | HTTP 상태와 응답 본문 |
|---|---|---|---|
| 1 | POST | 락 획득 | `200 ACQUIRED` |
| 2 | POST | 다른 연결에서 같은 락 획득 시도 | `409 BUSY` |

각 요청은 새 MySQL 연결에서 `GET_LOCK('coupon:7:member:42', 0)`을 호출한다. 성공한 연결은 HTTP 응답 뒤에도 유지한다. 이 단계에서는 앱을 종료하면 MySQL 세션이 닫히면서 락이 풀린다.
