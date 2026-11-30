package com.example.demo;

import java.net.URI;
import java.io.IOException;
import java.util.List;

import com.example.demo.service.CategoryService;
import com.example.demo.service.TodoService;
import com.example.demo.service.TodoAttachmentService;
import com.example.demo.service.MailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/todo")
@Tag(name = "ToDo", description = "ログインユーザーのToDoを管理するAPI")
public class TodoApiController {

	private final TodoService todoService;
	private final CategoryService categoryService;
	private final TodoAttachmentService todoAttachmentService;
	private final MailService mailService;

	public TodoApiController(
			TodoService todoService,
			CategoryService categoryService,
			TodoAttachmentService todoAttachmentService,
			MailService mailService) {
		this.todoService = todoService;
		this.categoryService = categoryService;
		this.todoAttachmentService = todoAttachmentService;
		this.mailService = mailService;
	}

	@GetMapping
	@Operation(summary = "ToDo一覧を取得")
	public ResponseEntity<ApiResponse<List<Todo>>> findAll(@AuthenticationPrincipal AuthenticatedUser user) {
		return ResponseEntity.ok(ApiResponse.success("ToDo一覧を取得しました", todoService.findAllForUser(user.getId())));
	}

	@GetMapping("/{id}")
	@Operation(summary = "ToDoを1件取得")
	public ResponseEntity<ApiResponse<Todo>> findById(
			@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
		Todo todo = todoService.findByIdForUser(id, user.getId());
		if (todo == null) {
			throw new TodoNotFoundException(id);
		}
		return ResponseEntity.ok(ApiResponse.success("ToDoを取得しました", todo));
	}

	@PostMapping
	@Operation(summary = "ToDoを作成")
	public ResponseEntity<ApiResponse<Todo>> create(
			@Valid @RequestBody TodoApiRequest request,
			@AuthenticationPrincipal AuthenticatedUser user,
			UriComponentsBuilder uriBuilder) {
		Category category = findCategory(request.categoryId());
		if (request.categoryId() != null && category == null) {
			throw new TodoNotFoundException("カテゴリが見つかりません: " + request.categoryId());
		}
		Todo todo = toTodo(request, user.getId(), category);
		todoService.register(todo);
		mailService.sendTodoCreatedNotification(user.getEmail(), todo.getTitle(), todo.getDeadline())
				.whenComplete((ignored, failure) -> {
					if (failure != null) {
						mailService.logAsyncFailure("ToDo creation notification for user " + user.getId(), failure);
					}
				});
		todo = todoService.findByIdForUser(todo.getId(), user.getId());
		URI location = uriBuilder.path("/api/todo/{id}").buildAndExpand(todo.getId()).toUri();
		return ResponseEntity.created(location).body(ApiResponse.success("ToDoを作成しました", todo));
	}

	@PutMapping("/{id}")
	@Operation(summary = "ToDoを更新")
	public ResponseEntity<ApiResponse<Todo>> update(
			@PathVariable Long id,
			@Valid @RequestBody TodoApiRequest request,
			@AuthenticationPrincipal AuthenticatedUser user) {
		Todo existing = todoService.findByIdForUser(id, user.getId());
		if (existing == null) {
			throw new TodoNotFoundException(id);
		}
		Category category = findCategory(request.categoryId());
		if (request.categoryId() != null && category == null) {
			throw new TodoNotFoundException("カテゴリが見つかりません: " + request.categoryId());
		}
		Todo update = toTodo(request, user.getId(), category);
		if (!todoService.update(id, update, user.getId())) {
			throw new TodoNotFoundException(id);
		}
		Todo todo = todoService.findByIdForUser(id, user.getId());
		return ResponseEntity.ok(ApiResponse.success("ToDoを更新しました", todo));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "ToDoを削除")
	public ResponseEntity<?> delete(
			@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
		if (todoService.findByIdForUser(id, user.getId()) == null) {
			throw new TodoNotFoundException(id);
		}
		try {
			todoAttachmentService.deleteAllForTodo(id);
		} catch (IOException exception) {
			throw new BusinessException("添付ファイルを削除できませんでした", exception);
		}
		if (!todoService.deleteById(id, user.getId())) {
			throw new TodoNotFoundException(id);
		}
		return ResponseEntity.noContent().build();
	}

	private Category findCategory(Long categoryId) {
		return categoryId == null ? null : categoryService.findById(categoryId);
	}

	private static Todo toTodo(TodoApiRequest request, Long userId, Category category) {
		Todo todo = new Todo();
		todo.setUserId(userId);
		todo.setTitle(request.title().trim());
		todo.setAuthor(request.author());
		todo.setCompleted(request.completed());
		todo.setPriority(request.priority() == null ? Priority.MEDIUM : request.priority());
		todo.setCategory(category);
		todo.setDeadline(request.deadline());
		return todo;
	}
}
