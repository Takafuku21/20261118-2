package com.example.demo.mapper;

import java.time.LocalDate;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TodoHistoryMapper {

	@Insert("""
			INSERT INTO todo_history (todo_id, user_id, operation_name, title, completed, priority, deadline)
			VALUES (#{todoId}, #{userId}, #{action}, #{title}, #{completed}, #{priority}, #{deadline})
			""")
	int insert(
			@Param("todoId") Long todoId,
			@Param("userId") Long userId,
			@Param("action") String action,
			@Param("title") String title,
			@Param("completed") Boolean completed,
			@Param("priority") String priority,
			@Param("deadline") LocalDate deadline);
}
