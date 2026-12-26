# MySQL Named Lock · 획득과 해제

회원 42의 쿠폰 7에 `coupon:7:member:42`라는 락 이름을 붙였다. POST로 획득하고 GET으로 소유자를 확인한 뒤 DELETE로 해제한다. [통합 테스트](src/test/java/com/laboratory/namedlock/NamedLockApiTest.java)

## 01–03 · HTTP 요청과 MySQL 세션의 수명

A와 B는 같은 서버로 보내는 두 번의 POST다. 매번 새 DB 연결을 사용한다. 같은 세션에서 같은 이름을 다시 획득하면 재진입으로 처리되기 때문이다. 아래 숫자는 실습 중 MySQL에서 관찰한 연결 ID다.

```mermaid
sequenceDiagram
    autonumber
    participant P as Postman
    participant S as Spring Boot
    participant A as MySQL 연결 11033
    participant M as MySQL 락 관리자
    P->>S: POST · 첫 요청 A
    S->>A: 새 연결 생성
    A->>M: GET_LOCK(name, 0)
    M-->>A: 1 · GRANTED
    A-->>S: 획득 성공
    Note over S,A: Service가 연결 11033을 보관
    S-->>P: 200 ACQUIRED
    Note over A,M: HTTP 응답 뒤에도 락 유지
    P->>S: GET · 소유자 조회
    S->>M: 별도 연결로 IS_USED_LOCK(name)
    M-->>S: 11033
    S-->>P: locked = true, ownerConnectionId = 11033
    P->>S: DELETE · 해제
    S->>A: 보관한 연결 사용
    A->>M: RELEASE_LOCK(name)
    M-->>A: 1 · 해제 성공
    S->>A: 연결 종료
    S-->>P: 200 RELEASED
```

GET은 조회하는 순간의 소유자 한 명을 알려 준다. 다른 앱이나 SQL 콘솔이 보유한 락도 조회된다. DELETE는 이 앱이 보관한 연결에서만 실행할 수 있다.

## 04 · 한 시점을 API와 MySQL에서 각각 관찰하기

아래는 **A가 보유 중이고 B가 기다리는 순간**이다. 이 단계의 POST는 즉시 응답하므로 대기자 B는 별도 SQL 콘솔에서 대기 시간을 지정해 재현한다. GET 응답만 보면 대기자가 있는지 알 수 없다.

```mermaid
flowchart TB
    A["연결 11033 · 명령 대기 중"] -->|GRANTED| L["coupon:7:member:42"]
    B["연결 11036 · GET_LOCK 실행 중"] -.->|PENDING| L
    L --> S["IS_USED_LOCK<br/>현재 소유자"]
    L --> T["metadata_locks<br/>현재 보유 및 대기 요청"]
    S --> R["GET 응답<br/>locked = true<br/>ownerConnectionId = 11033"]
    T --> Q["threads와 연결<br/>11033 · GRANTED<br/>11036 · PENDING"]
    style A fill:#dcfce7,stroke:#16a34a,color:#14532d
    style B fill:#ffedd5,stroke:#ea580c,color:#7c2d12
```

| 연결 ID | LOCK_STATUS | COMMAND | STATE | 관찰한 동작 |
|---|---|---|---|---|
| 11033 | GRANTED | Sleep | NULL | 락을 가진 채 다음 SQL을 기다린다. |
| 11036 | PENDING | Query | User lock | GET_LOCK이 아직 반환되지 않았다. |

`Sleep`은 실행 중인 SQL이 없다는 뜻이다. 따라서 소유자는 `Sleep`이면서 동시에 `GRANTED`일 수 있다. [관찰 쿼리](mysql/observe-lock.sql)는 `metadata_locks.OWNER_THREAD_ID`와 `threads.THREAD_ID`를 조인하고 `PROCESSLIST_ID`를 표시한다. 이 값이 GET의 `ownerConnectionId`와 같은 종류의 ID다.
