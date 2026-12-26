-- Step 04. 현재 쿠폰 락의 소유 연결과 대기 연결을 조회한다.
SELECT m.OBJECT_NAME AS lock_name,
       m.LOCK_STATUS AS lock_status,
       t.PROCESSLIST_ID AS connection_id,
       t.PROCESSLIST_COMMAND AS command,
       t.PROCESSLIST_STATE AS state,
       t.PROCESSLIST_TIME AS seconds_in_state,
       t.PROCESSLIST_INFO AS current_sql
FROM performance_schema.metadata_locks AS m
LEFT JOIN performance_schema.threads AS t ON t.THREAD_ID = m.OWNER_THREAD_ID
WHERE m.OBJECT_TYPE = 'USER LEVEL LOCK'
  AND m.OBJECT_NAME = 'coupon:7:member:42'
  AND m.LOCK_STATUS IN ('GRANTED', 'PENDING')
ORDER BY m.LOCK_STATUS, t.PROCESSLIST_ID;
