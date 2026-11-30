package com.example.demo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;

import com.example.demo.Todo;
import com.example.demo.mapper.TodoHistoryMapper;
import com.example.demo.mapper.TodoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class TodoServiceTest {
	@Mock private TodoMapper todoMapper;
	@Mock private TodoHistoryMapper todoHistoryMapper;
	@Mock private AuditLogService auditLogService;
	@InjectMocks private TodoService todoService;

	@BeforeEach
	void allowHistoryWrites() {
		lenient().when(todoHistoryMapper.insert(any(), any(), anyString(), any(), any(), any(), any())).thenReturn(1);
	}

	@Test
	@DisplayName("register inserts a todo and records CREATE history and audit")
	void registerCreatesTodo() {
		Todo todo = todo(7L, "new task");
		when(todoMapper.insert(todo)).thenAnswer(invocation -> { todo.setId(11L); return 1; });

		todoService.register(todo);

		assertEquals(11L, todo.getId());
		verify(todoMapper).insert(todo);
		verify(todoHistoryMapper).insert(11L, 7L, "CREATE", "new task", false, "MEDIUM", null);
		verify(auditLogService).record(11L, 7L, "CREATE", "SUCCESS", null);
	}

	@Test
	@DisplayName("findAllForUser returns the user's todos")
	void findAllForUser() {
		Todo expected = todo(7L, "task");
		when(todoMapper.findAll(7L, "createdAt", "desc")).thenReturn(List.of(expected));
		assertEquals(List.of(expected), todoService.findAllForUser(7L));
		verify(todoMapper).findAll(7L, "createdAt", "desc");
	}

	@Test
	@DisplayName("findByIdForUser scopes lookup to the user")
	void findByIdForUser() {
		Todo expected = todo(7L, "task");
		when(todoMapper.findByIdAndUserId(11L, 7L)).thenReturn(expected);
		assertEquals(expected, todoService.findByIdForUser(11L, 7L));
		verify(todoMapper).findByIdAndUserId(11L, 7L);
	}

	@Test
	@DisplayName("findPage returns mapper results and filtered total")
	void findPage() {
		Todo expected = todo(7L, "task");
		when(todoMapper.findPage("task", 3L, 7L, "title", "asc", 5, 5L)).thenReturn(List.of(expected));
		when(todoMapper.countFiltered("task", 3L, 7L)).thenReturn(6L);

		var page = todoService.findPage("task", 3L, PageRequest.of(1, 5), "title", "asc", 7L);

		assertEquals(List.of(expected), page.getContent());
		assertEquals(6L, page.getTotalElements());
		verify(todoMapper).findPage("task", 3L, 7L, "title", "asc", 5, 5L);
		verify(todoMapper).countFiltered("task", 3L, 7L);
	}

	@Test
	@DisplayName("findForExport forwards filters and ordering")
	void findForExport() {
		Todo expected = todo(7L, "task");
		when(todoMapper.findForExport("task", 3L, 7L, "deadline", "asc")).thenReturn(List.of(expected));
		assertEquals(List.of(expected), todoService.findForExport("task", 3L, "deadline", "asc", 7L));
		verify(todoMapper).findForExport("task", 3L, 7L, "deadline", "asc");
	}

	@Test
	@DisplayName("findById returns the matching todo")
	void findById() {
		Todo expected = todo(7L, "task");
		when(todoMapper.findById(11L)).thenReturn(expected);
		assertEquals(expected, todoService.findById(11L));
		verify(todoMapper).findById(11L);
	}

	@Test
	@DisplayName("deleteById records history after deleting the todo")
	void deleteById() {
		Todo existing = todo(7L, "remove me");
		existing.setId(11L);
		when(todoMapper.findByIdAndUserId(11L, 7L)).thenReturn(existing);
		when(todoMapper.deleteById(11L, 7L)).thenReturn(1);

		assertTrue(todoService.deleteById(11L, 7L));

		verify(todoMapper).deleteById(11L, 7L);
		verify(todoHistoryMapper).insert(11L, 7L, "DELETE", "remove me", false, "MEDIUM", null);
		verify(auditLogService).record(11L, 7L, "DELETE", "SUCCESS", null);
	}

	@Test
	@DisplayName("deleteById returns false when no row was deleted")
	void deleteByIdNotFound() {
		when(todoMapper.findByIdAndUserId(11L, 7L)).thenReturn(todo(7L, "task"));
		when(todoMapper.deleteById(11L, 7L)).thenReturn(0);
		assertFalse(todoService.deleteById(11L, 7L));
		verify(auditLogService).record(11L, 7L, "DELETE", "NOT_FOUND", null);
		verify(todoHistoryMapper, never()).insert(any(), any(), anyString(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("deleteByIds returns zero for an empty selection")
	void deleteByIdsEmpty() {
		assertEquals(0, todoService.deleteByIds(List.of(), 7L));
		verifyNoInteractions(todoMapper, todoHistoryMapper, auditLogService);
	}

	@Test
	@DisplayName("deleteByIds deletes existing selected todos and records history")
	void deleteByIds() {
		Todo existing = todo(7L, "remove me");
		existing.setId(11L);
		when(todoMapper.findByIdAndUserId(11L, 7L)).thenReturn(existing);
		when(todoMapper.findByIdAndUserId(12L, 7L)).thenReturn(null);
		when(todoMapper.deleteById(11L, 7L)).thenReturn(1);

		assertEquals(1, todoService.deleteByIds(List.of(11L, 12L), 7L));

		verify(todoMapper).deleteById(11L, 7L);
		verify(todoHistoryMapper).insert(11L, 7L, "DELETE", "remove me", false, "MEDIUM", null);
		verify(auditLogService).record(null, 7L, "DELETE_BULK", "SUCCESS", "count=1");
	}

	@Test
	@DisplayName("update sets the ID and records UPDATE history")
	void update() {
		Todo updated = todo(7L, "updated");
		when(todoMapper.update(updated, 7L)).thenReturn(1);
		assertTrue(todoService.update(11L, updated, 7L));
		assertEquals(11L, updated.getId());
		verify(todoMapper).update(updated, 7L);
		verify(todoHistoryMapper).insert(11L, 7L, "UPDATE", "updated", false, "MEDIUM", null);
		verify(auditLogService).record(11L, 7L, "UPDATE", "SUCCESS", null);
	}

	@Test
	@DisplayName("update returns false when the todo does not exist")
	void updateNotFound() {
		Todo updated = todo(7L, "updated");
		when(todoMapper.update(updated, 7L)).thenReturn(0);
		assertFalse(todoService.update(11L, updated, 7L));
		verify(auditLogService).record(11L, 7L, "UPDATE", "NOT_FOUND", null);
	}

	@Test
	@DisplayName("toggleCompleted stores history for the changed todo")
	void toggleCompleted() {
		Todo changed = todo(7L, "task");
		changed.setId(11L);
		changed.setCompleted(true);
		when(todoMapper.toggleCompleted(11L, 7L)).thenReturn(1);
		when(todoMapper.findByIdAndUserId(11L, 7L)).thenReturn(changed);
		assertTrue(todoService.toggleCompleted(11L, 7L));
		verify(todoHistoryMapper).insert(11L, 7L, "TOGGLE_COMPLETED", "task", true, "MEDIUM", null);
		verify(auditLogService).record(11L, 7L, "TOGGLE_COMPLETED", "SUCCESS", null);
	}

	@Test
	@DisplayName("toggleCompleted returns false when the todo is missing")
	void toggleCompletedNotFound() {
		when(todoMapper.toggleCompleted(11L, 7L)).thenReturn(0);
		assertFalse(todoService.toggleCompleted(11L, 7L));
		verify(auditLogService).record(11L, 7L, "TOGGLE_COMPLETED", "NOT_FOUND", null);
	}

	private static Todo todo(Long userId, String title) {
		Todo todo = new Todo();
		todo.setUserId(userId);
		todo.setTitle(title);
		return todo;
	}
}
