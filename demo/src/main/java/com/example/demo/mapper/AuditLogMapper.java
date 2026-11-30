package com.example.demo.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AuditLogMapper {

	@Insert("""
			INSERT INTO audit_logs (todo_id, user_id, operation_name, outcome, details)
			VALUES (#{todoId}, #{userId}, #{action}, #{outcome}, #{details})
			""")
	int insert(
			@Param("todoId") Long todoId,
			@Param("userId") Long userId,
			@Param("action") String action,
			@Param("outcome") String outcome,
			@Param("details") String details);
}
