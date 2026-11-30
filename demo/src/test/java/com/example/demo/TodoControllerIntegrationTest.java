package com.example.demo;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:todo-controller-test;DB_CLOSE_DELAY=-1",
		"app.file-storage-dir=target/todo-controller-test-uploads"
})
@AutoConfigureMockMvc
@Transactional
class TodoControllerIntegrationTest {
	@Autowired private MockMvc mockMvc;
	@Autowired private JdbcTemplate jdbcTemplate;
	private Long userId;
	private AuthenticatedUser principal;

	@BeforeEach
	void createTestUser() {
		jdbcTemplate.update("INSERT INTO users (username, password, role) VALUES (?, ?, ?)",
				"todo-controller-test", "unused", "USER");
		userId = jdbcTemplate.queryForObject(
				"SELECT id FROM users WHERE username = ?", Long.class, "todo-controller-test");
		UserAccount account = new UserAccount();
		account.setId(userId);
		account.setUsername("todo-controller-test");
		account.setPassword("unused");
		account.setRole("USER");
		principal = new AuthenticatedUser(account, "ROLE_USER");
	}

	@Test
	void getTodoListRendersListView() throws Exception {
		mockMvc.perform(get("/todo").with(user(principal)))
				.andExpect(status().isOk())
				.andExpect(view().name("todo/list"))
				.andExpect(model().attributeExists("todos", "page", "categories"));
	}

	@Test
	void getNewTodoRendersFormView() throws Exception {
		mockMvc.perform(get("/todo/new").with(user(principal)))
				.andExpect(status().isOk())
				.andExpect(view().name("todo/form"))
				.andExpect(model().attributeExists("todoForm", "categories"));
	}

	@Test
	void postTodoCreatesRowAndRedirectsToList() throws Exception {
		mockMvc.perform(post("/todo/complete")
					.with(user(principal))
					.with(csrf())
					.param("title", "integration task")
					.param("author", "test author")
					.param("priority", "HIGH"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/todo"));

		org.junit.jupiter.api.Assertions.assertEquals(1, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM todos WHERE user_id = ? AND title = ? AND priority = ?",
				Integer.class, userId, "integration task", "HIGH"));
	}

	@Test
	void getCompleteRedirectsToNewForm() throws Exception {
		mockMvc.perform(get("/todo/complete").with(user(principal)))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/todo/new"));
	}
}
