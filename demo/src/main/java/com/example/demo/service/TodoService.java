package com.example.demo.service;

import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.BusinessException;
import com.example.demo.Todo;
import com.example.demo.mapper.TodoHistoryMapper;
import com.example.demo.mapper.TodoMapper;

@Service
public class TodoService {

	private final TodoMapper todoMapper;
	private final TodoHistoryMapper todoHistoryMapper;
	private final AuditLogService auditLogService;

	public TodoService(TodoMapper todoMapper, TodoHistoryMapper todoHistoryMapper, AuditLogService auditLogService) {
		this.todoMapper = todoMapper;
		this.todoHistoryMapper = todoHistoryMapper;
		this.auditLogService = auditLogService;
	}

	@Transactional(rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
	public void register(Todo todo) {
		try {
			todoMapper.insert(todo);
			insertHistory(todo, "CREATE");
			scheduleAudit(todo.getId(), todo.getUserId(), "CREATE", "SUCCESS", null);
		} catch (RuntimeException exception) {
			recordFailure(todo.getId(), todo.getUserId(), "CREATE", exception);
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public List<Todo> findAllForUser(Long userId) {
		return todoMapper.findAll(userId, "createdAt", "desc");
	}

	@Transactional(readOnly = true)
	public Todo findByIdForUser(Long id, Long userId) {
		return todoMapper.findByIdAndUserId(id, userId);
	}

	@Transactional(readOnly = true)
	public Page<Todo> findPage(
			String keyword,
			Long categoryId,
			Pageable pageable,
			String sort,
			String direction,
			Long userId) {
		List<Todo> todos = todoMapper.findPage(
				keyword, categoryId, userId, sort, direction, pageable.getPageSize(), pageable.getOffset());
		return new PageImpl<>(todos, pageable, todoMapper.countFiltered(keyword, categoryId, userId));
	}

	@Transactional(readOnly = true)
	public List<Todo> findForExport(String keyword, Long categoryId, String sort, String direction, Long userId) {
		return todoMapper.findForExport(keyword, categoryId, userId, sort, direction);
	}

	@PreAuthorize("@todoSecurityService.isOwner(#id, principal)")
	@Transactional(readOnly = true)
	public Todo findById(@P("id") Long id) {
		return todoMapper.findById(id);
	}

	@PreAuthorize("@todoSecurityService.isOwner(#id, principal)")
	@Transactional(rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
	public boolean deleteById(@P("id") Long id, Long userId) {
		try {
			Todo existing = findTodo(id, userId);
			if (todoMapper.deleteById(id, userId) == 0) {
				scheduleAudit(id, userId, "DELETE", "NOT_FOUND", null);
				return false;
			}
			insertHistory(existing, "DELETE");
			scheduleAudit(id, userId, "DELETE", "SUCCESS", null);
			return true;
		} catch (RuntimeException exception) {
			recordFailure(id, userId, "DELETE", exception);
			throw exception;
		}
	}

	@Transactional(rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
	public int deleteByIds(List<Long> ids, Long userId) {
		if (ids == null || ids.isEmpty()) {
			return 0;
		}
		try {
			List<Todo> existing = ids.stream()
					.map(id -> findTodo(id, userId))
					.filter(Objects::nonNull)
					.toList();
			int deleted = 0;
			for (Todo todo : existing) {
				if (todoMapper.deleteById(todo.getId(), userId) > 0) {
					insertHistory(todo, "DELETE");
					deleted++;
				}
			}
			scheduleAudit(null, userId, "DELETE_BULK", "SUCCESS", "count=" + deleted);
			return deleted;
		} catch (RuntimeException exception) {
			recordFailure(null, userId, "DELETE_BULK", exception);
			throw exception;
		}
	}

	@PreAuthorize("@todoSecurityService.isOwner(#id, principal)")
	@Transactional(rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
	public boolean update(@P("id") Long id, Todo todo, Long userId) {
		try {
			todo.setId(id);
			if (todoMapper.update(todo, userId) == 0) {
				scheduleAudit(id, userId, "UPDATE", "NOT_FOUND", null);
				return false;
			}
			insertHistory(todo, "UPDATE");
			scheduleAudit(id, userId, "UPDATE", "SUCCESS", null);
			return true;
		} catch (RuntimeException exception) {
			recordFailure(id, userId, "UPDATE", exception);
			throw exception;
		}
	}

	@PreAuthorize("@todoSecurityService.isOwner(#id, principal)")
	@Transactional(rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
	public boolean toggleCompleted(@P("id") Long id, Long userId) {
		try {
			if (todoMapper.toggleCompleted(id, userId) == 0) {
				scheduleAudit(id, userId, "TOGGLE_COMPLETED", "NOT_FOUND", null);
				return false;
			}
			insertHistory(findTodo(id, userId), "TOGGLE_COMPLETED");
			scheduleAudit(id, userId, "TOGGLE_COMPLETED", "SUCCESS", null);
			return true;
		} catch (RuntimeException exception) {
			recordFailure(id, userId, "TOGGLE_COMPLETED", exception);
			throw exception;
		}
	}

	private Todo findTodo(Long id, Long userId) {
		return userId == null ? todoMapper.findById(id) : todoMapper.findByIdAndUserId(id, userId);
	}

	private void insertHistory(Todo todo, String action) {
		if (todo == null) {
			throw new IllegalStateException("ToDo snapshot was not found for history");
		}
		int inserted = todoHistoryMapper.insert(
				todo.getId(), todo.getUserId(), action, todo.getTitle(), todo.isCompleted(),
				todo.getPriority() == null ? null : todo.getPriority().name(), todo.getDeadline());
		if (inserted != 1) {
			throw new IllegalStateException("ToDo history was not recorded");
		}
	}

	private void recordAudit(Long todoId, Long userId, String action, String outcome, String details) {
		auditLogService.record(todoId, userId, action, outcome, details);
	}

	private void scheduleAudit(Long todoId, Long userId, String action, String outcome, String details) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			recordAudit(todoId, userId, action, outcome, details);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				String completedOutcome = status == STATUS_COMMITTED ? outcome : "ROLLED_BACK";
				recordAudit(todoId, userId, action, completedOutcome, details);
			}
		});
	}

	private void recordFailure(Long todoId, Long userId, String action, RuntimeException exception) {
		try {
			recordAudit(todoId, userId, action, "FAILURE", exception.getMessage());
		} catch (RuntimeException auditException) {
			exception.addSuppressed(auditException);
		}
	}
}
