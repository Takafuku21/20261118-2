package com.example.demo.service;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
	private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

	/**
	 * Asynchronously records the notification request. Replace this delivery point with an SMTP or
	 * provider client when mail credentials and delivery policy are configured.
	 */
	@Async("emailExecutor")
	public CompletableFuture<String> sendTodoCreatedNotification(Long userId, Long todoId, String title) {
		String receipt = "Notification queued for user " + userId + " about todo " + todoId;
		logger.info("{}: {}", receipt, title);
		return CompletableFuture.completedFuture(receipt);
	}

	/** A fire-and-forget path whose uncaught failures are forwarded by AsyncConfig. */
	@Async("emailExecutor")
	public void sendSystemNotification(String message) {
		logger.info("Async system notification: {}", message);
	}
}
