package com.laboratory.namedlock.service;

import org.springframework.stereotype.Service;

import com.laboratory.namedlock.repository.NamedLockRepository;
import com.laboratory.namedlock.repository.NamedLockRepository.LockSession;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NamedLockService {

	private static final String LOCK_NAME = "coupon:7:member:42";

	private final NamedLockRepository repository;
	private LockSession owner;

	public record LockStatus(String name, boolean locked, Long ownerConnectionId) {}

	public LockStatus status() {
		// 다른 앱이나 SQL 콘솔에서 획득한 락도 MySQL에서 직접 확인한다.
		Long ownerId = repository.findOwnerConnectionId(LOCK_NAME);
		return new LockStatus(LOCK_NAME, ownerId != null, ownerId);
	}

	public boolean acquire(int timeoutSeconds) {
		// MySQL에서 대기하는 동안 다른 요청이 release()를 실행할 수 있어야 한다.
		var acquired = repository.tryAcquire(LOCK_NAME, timeoutSeconds);
		if (acquired.isEmpty()) {
			return false;
		}

		synchronized (this) {
			// DB에서 이전 연결이 끊겨 다시 획득한 경우, 남은 세션도 정리한다.
			closeOwner();
			owner = acquired.get();
		}
		return true;
	}

	public synchronized boolean release() {
		if (owner == null) {
			return false;
		}

		try {
			return repository.release(owner);
		} finally {
			closeOwner();
		}
	}

	@PreDestroy
	synchronized void closeOwner() {
		if (owner != null) {
			owner.close();
			owner = null;
		}
	}
}
