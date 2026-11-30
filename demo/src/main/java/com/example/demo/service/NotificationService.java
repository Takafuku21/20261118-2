package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/** Fire-and-forget notifications, including reports of failed asynchronous tasks. */
@Service
public class NotificationService {
	private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

	@Async("emailExecutor")
	public void sendSystemNotification(String message) {
		logger.info("Async system notification: {}", message);
	}
}
