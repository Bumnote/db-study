package com.laboratory.basic.repository;

import java.sql.SQLException;

import com.laboratory.basic.domain.Member;

/**
 * 인터페이스를 사용하는 이유가 사라지는 상황
 */
public interface MemberRepositoryEx {

	Member save(Member member) throws SQLException;

	Member findById(String memberId) throws SQLException;

	void update(String memberId, int money) throws SQLException;

	void delete(String memberId) throws SQLException;
}
