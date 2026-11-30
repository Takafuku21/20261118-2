package com.example.demo.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.mapper.AuditLogMapper;

@Service
public class AuditLogService {

	private final AuditLogMapper auditLogMapper;

	public AuditLogService(AuditLogMapper auditLogMapper) {
		this.auditLogMapper = auditLogMapper;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
	public void record(Long todoId, Long userId, String action, String outcome, String details) {
		String safeDetails = details == null ? null : details.substring(0, Math.min(details.length(), 1000));
		auditLogMapper.insert(todoId, userId, action, outcome, safeDetails);
	}
}
