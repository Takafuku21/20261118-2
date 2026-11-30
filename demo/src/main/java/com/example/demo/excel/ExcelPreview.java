package com.example.demo.excel;

import java.time.Instant;
import java.util.List;

public record ExcelPreview(String token, Long userId, Instant expiresAt, List<ExcelRow> rows) {
	public long getValidCount() {
		long count = 0;
		for (ExcelRow row : rows) if (row.isValid()) count++;
		return count;
	}
	public long getErrorCount() { return rows.size() - getValidCount(); }
}
