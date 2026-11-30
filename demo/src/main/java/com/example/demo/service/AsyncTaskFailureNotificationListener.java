package com.example.demo.service;

import com.example.demo.AsyncTaskFailureEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AsyncTaskFailureNotificationListener {
	private final NotificationService notificationService;

	public AsyncTaskFailureNotificationListener(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@EventListener
	public void notifyOnFailure(AsyncTaskFailureEvent event) {
		notificationService.sendSystemNotification(
				"Async method failed: " + event.method() + " (" + event.message() + ")");
	}
}
