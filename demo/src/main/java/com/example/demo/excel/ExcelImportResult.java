package com.example.demo.excel;

import java.util.List;

public record ExcelImportResult(int registered, List<String> errors) {
	public int getErrorCount() { return errors.size(); }
}
