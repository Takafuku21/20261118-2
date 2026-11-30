package com.example.demo.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.example.demo.TodoReminder;
import com.example.demo.mapper.TodoMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TodoReminderScheduler {
	private static final Logger logger = LoggerFactory.getLogger(TodoReminderScheduler.class);
	private final TodoMapper todoMapper;
	private final MailService mailService;
	private final int reminderDays;
	private final ZoneId zoneId;

	public TodoReminderScheduler(
			TodoMapper todoMapper,
			MailService mailService,
			@Value("${app.mail.reminder-days:3}") int reminderDays,
			@Value("${app.mail.reminder-zone:Asia/Tokyo}") String reminderZone) {
		this.todoMapper = todoMapper;
		this.mailService = mailService;
		this.reminderDays = reminderDays;
		this.zoneId = ZoneId.of(reminderZone);
	}

	@Scheduled(cron = "${app.mail.reminder-cron:0 0 9 * * *}", zone = "${app.mail.reminder-zone:Asia/Tokyo}")
	public void sendDueReminders() {
		LocalDate today = LocalDate.now(zoneId);
		List<TodoReminder> dueTodos = todoMapper.findDueReminders(today, today.plusDays(reminderDays));
		Map<String, List<TodoReminder>> byEmail = dueTodos.stream()
				.collect(Collectors.groupingBy(TodoReminder::getEmail));
		byEmail.forEach((email, reminders) -> {
			String username = reminders.get(0).getUsername();
			mailService.sendDeadlineReminder(email, username, reminders)
					.whenComplete((ignored, failure) -> {
						if (failure != null) {
							mailService.logAsyncFailure("deadline reminder for " + email, failure);
						}
					});
		});
		logger.info("Queued deadline reminders for {} email address(es)", byEmail.size());
	}
}
