package com.example.demo.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.example.demo.Todo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@MybatisTest
@Transactional
class TodoMapperTest {
	@Autowired private TodoMapper todoMapper;
	@Autowired private JdbcTemplate jdbcTemplate;
	private Long userId;

	@BeforeEach
	void createTestUser() {
		jdbcTemplate.update("INSERT INTO users (username, password, role) VALUES (?, ?, ?)",
				"todo-mapper-test", "unused", "USER");
		userId = jdbcTemplate.queryForObject(
				"SELECT id FROM users WHERE username = ?", Long.class, "todo-mapper-test");
	}

	@Test
	@DisplayName("CRUD operations insert, read, update, toggle, and delete todos")
	void crudOperations() {
		Todo todo = new Todo();
		todo.setUserId(userId);
		todo.setTitle("mapper task");
		todo.setAuthor("mapper tester");
		assertEquals(1, todoMapper.insert(todo));
		assertNotNull(todo.getId());

		Todo inserted = todoMapper.findById(todo.getId());
		assertEquals("mapper task", inserted.getTitle());
		assertEquals(userId, inserted.getUserId());
		assertEquals(1, todoMapper.findAll(userId, "title", "asc").size());
		assertEquals(todo.getId(), todoMapper.findByIdAndUserId(todo.getId(), userId).getId());

		inserted.setTitle("updated task");
		assertEquals(1, todoMapper.update(inserted, userId));
		assertEquals("updated task", todoMapper.findById(todo.getId()).getTitle());
		assertEquals(1, todoMapper.toggleCompleted(todo.getId(), userId));
		assertTrue(todoMapper.findById(todo.getId()).isCompleted());

		assertEquals(1, todoMapper.deleteById(todo.getId(), userId));
		assertNull(todoMapper.findById(todo.getId()));
	}

	@Test
	@DisplayName("filtered queries and bulk deletes operate within a user scope")
	void filteredAndBulkOperations() {
		Todo first = insert("alpha task");
		Todo second = insert("beta task");
		assertEquals(2, todoMapper.findPage(null, null, userId, "title", "asc", 10, 0).size());
		assertEquals(1L, todoMapper.countFiltered("alpha", null, userId));
		assertEquals(List.of(first.getId()), todoMapper.searchByTitle("alpha", userId, "title", "asc")
				.stream().map(Todo::getId).toList());
		assertEquals(1, todoMapper.deleteByIds(List.of(first.getId()), userId));
		assertEquals(1, todoMapper.deleteAllByUserId(userId));
		assertEquals(0, todoMapper.findAll(userId, "createdAt", "desc").size());
	}

	private Todo insert(String title) {
		Todo todo = new Todo();
		todo.setUserId(userId);
		todo.setTitle(title);
		todoMapper.insert(todo);
		return todo;
	}
}
