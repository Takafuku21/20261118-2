package com.example.demo.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.example.demo.TodoReminder;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Service
public class MailService {
	private static final Logger logger = LoggerFactory.getLogger(MailService.class);
	private final JavaMailSender mailSender;
	private final SpringTemplateEngine templateEngine;
	private final String mode;
	private final String from;

	public MailService(
			JavaMailSender mailSender,
			SpringTemplateEngine templateEngine,
			@Value("${app.mail.mode:log}") String mode,
			@Value("${app.mail.from:}") String from) {
		this.mailSender = mailSender;
		this.templateEngine = templateEngine;
		this.mode = mode;
		this.from = from;
	}

	@Async("emailExecutor")
	public CompletableFuture<Void> sendTextEmail(String to, String subject, String body) {
		if (to == null || to.isBlank()) {
			logger.debug("Skipping text email because no recipient address is configured");
			return CompletableFuture.completedFuture(null);
		}
		if (isLogOnly()) {
			logger.info("[MAIL LOG] To: {}\nSubject: {}\n{}", to, subject, body);
			return CompletableFuture.completedFuture(null);
		}
		SimpleMailMessage message = new SimpleMailMessage();
		if (from != null && !from.isBlank()) {
			message.setFrom(from);
		}
		message.setTo(to);
		message.setSubject(subject);
		message.setText(body);
		mailSender.send(message);
		return CompletableFuture.completedFuture(null);
	}

	@Async("emailExecutor")
	public CompletableFuture<Void> sendTodoCreatedNotification(String to, String title, LocalDate deadline) {
		if (to == null || to.isBlank()) {
			logger.debug("Skipping ToDo notification because no recipient address is configured");
			return CompletableFuture.completedFuture(null);
		}
		Map<String, Object> model = new HashMap<>();
		model.put("title", title);
		model.put("deadline", deadline);
		String plainText = "ToDoを登録しました: " + title
				+ (deadline == null ? "" : " (期限: " + deadline + ")");
		deliverHtml(to, "ToDoを登録しました", "mail/todo-created", model, plainText);
		return CompletableFuture.completedFuture(null);
	}

	@Async("emailExecutor")
	public CompletableFuture<Void> sendDeadlineReminder(
			String to, String username, List<TodoReminder> reminders) {
		if (to == null || to.isBlank() || reminders.isEmpty()) {
			return CompletableFuture.completedFuture(null);
		}
		Map<String, Object> model = new HashMap<>();
		model.put("username", username);
		model.put("reminders", reminders);
		String plainText = new StringBuilder("期限が近いToDoがあります。\n")
				.append(reminders.stream()
						.map(item -> "- " + item.getTitle() + " (" + item.getDeadline() + ")")
						.reduce((left, right) -> left + "\n" + right)
						.orElse("")).toString();
		deliverHtml(to, "期限が近いToDoのお知らせ", "mail/deadline-reminder", model, plainText);
		return CompletableFuture.completedFuture(null);
	}

	private void deliverHtml(
			String to, String subject, String template, Map<String, Object> model, String plainText) {
		Context context = new Context();
		context.setVariables(model);
		String html = templateEngine.process(template, context);
		if (isLogOnly()) {
			logger.info("[MAIL LOG] To: {}\nSubject: {}\nText: {}\nHTML:\n{}", to, subject, plainText, html);
			return;
		}
		try {
			MimeMessage message = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
			if (from != null && !from.isBlank()) {
				helper.setFrom(from);
			}
			helper.setTo(to);
			helper.setSubject(subject);
			helper.setText(plainText, html);
			mailSender.send(message);
		} catch (Exception exception) {
			throw new IllegalStateException("Could not send email to " + to, exception);
		}
	}

	private boolean isLogOnly() {
		return !"smtp".equalsIgnoreCase(mode);
	}

	public void logAsyncFailure(String description, Throwable failure) {
		logger.error("Could not send {}", description, failure);
	}
}
