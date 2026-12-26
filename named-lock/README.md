# MySQL Named Lock · 소유와 대기

**첫 번째 요청의 응답은 이미 끝났는데, 두 번째 요청은 왜 기다릴까?**

회원 42의 쿠폰 7에 `coupon:7:member:42`라는 락 이름을 붙였다. HTTP 응답이 끝나도 첫 번째 MySQL 연결이 락을 계속 갖고 있다. 두 번째 연결은 그 락을 얻거나, 기다릴 수 있는 시간이 끝나야 응답을 받는다.

[Postman 실습 순서](postman/README.md) · [컬렉션](postman/step05.postman_collection.json) · [MySQL 관찰 쿼리](mysql/observe-lock.sql) · [통합 테스트](src/test/java/com/laboratory/namedlock/NamedLockApiTest.java)

## 학습 흐름

```mermaid
flowchart LR
    A["01 · 획득<br/>GET_LOCK"] --> B["02 · 해제<br/>RELEASE_LOCK"]
    B --> C["03 · 소유자 조회<br/>IS_USED_LOCK"]
    C --> D["04 · DB 관찰<br/>metadata_locks"]
    D --> E["05 · 대기와 시간 초과<br/>timeout"]
    style E fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
```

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

아래는 **A가 보유 중이고 B가 기다리는 순간**이다. GET 응답만 보면 대기자가 있는지 알 수 없다.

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

## 05 · 이미 소유자가 있을 때 두 번째 요청의 세 가지 결과

```mermaid
flowchart TD
    B["B · 새 연결에서 GET_LOCK 요청"] --> Free{"다른 세션이 보유 중인가?"}
    Free -->|아니요| Success["1 · GRANTED<br/>200 ACQUIRED"]
    Free -->|예| Wait{"대기 시간이 0초인가?"}
    Wait -->|예| Busy["0 · 즉시 거절<br/>409 BUSY"]
    Wait -->|아니요| Pending["PENDING<br/>B의 HTTP 응답도 대기 중"]
    Pending -->|기한 안에 B가 획득| Success
    Pending -->|획득하지 못한 채 기한 경과| Timeout["0 · 대기 시간 초과<br/>409 TIMEOUT"]
    Busy --> Close["B의 연결만 종료"]
    Timeout --> Close
    style Success fill:#dcfce7,stroke:#16a34a,color:#14532d
    style Pending fill:#ffedd5,stroke:#ea580c,color:#7c2d12
    style Timeout fill:#fee2e2,stroke:#dc2626,color:#7f1d1d
```

`POST /api/locks/coupon?timeout=30`에서 **30초는 B가 락을 얻기 위해 기다릴 수 있는 최대 시간**이다. A의 락이 30초 뒤 자동 해제되지는 않는다. 생략하면 기존 동작과 같은 0초다. 데모 API는 무기한 대기를 피하려고 0~60초의 정수만 받는다. 범위를 벗어나거나 숫자가 아니면 HTTP 400을 반환한다.

### 05-A · 바로 거절되는 경우

```mermaid
sequenceDiagram
    participant A as 연결 A
    participant M as MySQL
    participant B as 연결 B
    A->>M: GET_LOCK(name, 0)
    M-->>A: 1 · 획득
    B->>M: GET_LOCK(name, 0)
    M-->>B: 0 · 즉시 반환
    Note over B: 409 BUSY · 연결 종료
    Note over A,M: 기존 소유자는 A 그대로
```

0초 요청은 바로 끝나므로 콘솔에서 지속적인 PENDING 행을 보기 어렵다.

### 05-B · 먼저 해제하면 대기자가 획득한다

```mermaid
sequenceDiagram
    autonumber
    participant A as 요청 A
    participant B as 요청 B
    participant S as Spring Boot
    participant M as MySQL
    A->>S: POST · timeout 0
    S->>M: 연결 11033 · GET_LOCK
    M-->>S: 1
    S-->>A: 200 ACQUIRED
    B->>S: POST · timeout 30
    S->>M: 연결 11036 · GET_LOCK
    Note over S,M: 11033 GRANTED / 11036 PENDING
    Note over B: 아직 응답 없음
    A->>S: 별도 탭에서 DELETE
    S->>M: 연결 11033 · RELEASE_LOCK
    M-->>S: 해제 성공
    S-->>A: 200 RELEASED
    M-->>S: 연결 11036의 GET_LOCK이 1 반환
    S-->>B: 200 ACQUIRED
    Note over S,M: 11036 GRANTED · 새 소유자
    B->>S: DELETE
    S->>M: 연결 11036 · RELEASE_LOCK
    M-->>S: 해제 성공
    S-->>B: 200 RELEASED
```

**연결별로 보면 B가 사용하던 ID가 그대로 유지된다.** A의 락을 풀어도 B가 이어서 획득하면 GET이 계속 `locked: true`로 보일 수 있다. 이때는 소유자 ID가 바뀌었는지 확인한다.

```mermaid
flowchart LR
    T1["① 첫 요청 성공<br/>11033 GRANTED"] --> T2["② 두 번째 요청 대기<br/>11033 GRANTED<br/>11036 PENDING"]
    T2 -->|첫 DELETE| T3["③ 두 번째 요청 성공<br/>11036 GRANTED"]
    T3 -->|두 번째 DELETE| T4["④ 정리 완료<br/>0행"]
    style T2 fill:#ffedd5,stroke:#ea580c,color:#7c2d12
    style T3 fill:#dcfce7,stroke:#16a34a,color:#14532d
```

그림은 대기자가 한 명인 경우다. 대기자가 여러 명이면 획득 순서가 보장되지 않는다. 해제 요청과 새 획득 요청의 HTTP 응답 도착 순서도 달라질 수 있다.

### 05-C · 대기 시간이 끝나도 기존 소유자는 유지된다

```mermaid
sequenceDiagram
    participant A as 연결 11041
    participant M as MySQL
    participant B as 연결 11044
    A->>M: GET_LOCK(name, 0)
    M-->>A: 1 · GRANTED
    B->>M: GET_LOCK(name, 5)
    Note over A,B: 11041 GRANTED / 11044 PENDING
    Note over M,B: 5초 동안 A가 해제하지 않음
    M-->>B: 0 · 대기 종료
    Note over B: 409 TIMEOUT · 연결 11044 종료
    Note over A,M: 11041 GRANTED 유지
    A->>M: 이후 DELETE로 RELEASE_LOCK
    M-->>A: 1 · 남은 행 없음
```

실측한 B의 HTTP 응답 시간은 약 5.02초였다. 기한이 지나면 대기 행이 사라진다. API의 `TIMEOUT`은 이미 종료된 요청의 결과이므로 조회 시점에 `TIMEOUT` 행이 계속 남기를 기대할 수 없다.

### 05-D · 대기하는 동안 DELETE가 실행될 수 있는 이유

기존에는 `acquire()` 메서드 전체에 `synchronized`가 걸려 있었다. B가 DB 응답을 기다리는 동안 동일한 Service 객체의 `release()`도 실행되지 못했다. Step 05에서 공유 세션을 변경할 때만 Java 모니터를 잡도록 획득 범위를 줄였다.

```mermaid
flowchart LR
    subgraph Before["변경 전 · POST가 Java 모니터를 계속 보유"]
        direction TB
        B1["B · acquire 진입"] --> B2["GET_LOCK 대기"]
        B2 --> B3["A의 해제가 필요"]
        B3 --> B4["DELETE도 같은 모니터 대기"]
        B4 -.->|B의 시간 초과까지 지연| B2
    end
    subgraph After["변경 후 · DB 대기 중에는 Java 모니터를 잡지 않음"]
        direction TB
        N1["B · GET_LOCK 대기"] --> N2["다른 스레드가 DELETE 처리 가능"]
        N2 --> N3["A 해제 및 기존 세션 정리"]
        N3 --> N4["B가 획득한 세션을 동기화 구간에서 보관"]
    end
    style B4 fill:#fee2e2,stroke:#dc2626,color:#7f1d1d
    style N4 fill:#dcfce7,stroke:#16a34a,color:#14532d
```

| 계층 | 책임 |
|---|---|
| [Controller](src/main/java/com/laboratory/namedlock/controller/NamedLockController.java) | 대기 시간을 검증하고 즉시 거절과 시간 초과를 다른 응답으로 구분한다. |
| [Service](src/main/java/com/laboratory/namedlock/service/NamedLockService.java) | 성공한 세션만 보관하고 DELETE에서 현재 보유 세션을 해제한다. |
| [Repository](src/main/java/com/laboratory/namedlock/repository/NamedLockRepository.java) | 새 연결로 GET_LOCK을 실행하고 실패한 연결을 닫는다. 조회는 별도 연결, 해제는 소유 연결에서 실행한다. |

이 앱은 클라이언트별 소유권을 구분하지 않는 단일 락 데모다. 대기 중인 POST마다 HTTP 처리 스레드와 MySQL 연결 하나를 사용한다. 위 그림의 DELETE는 B의 대기를 취소하는 동작이 아니라 **같은 앱에 보관된 현재 소유자의 락을 해제**하는 동작이다.
