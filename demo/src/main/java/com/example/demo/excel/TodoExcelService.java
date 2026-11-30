package com.example.demo.excel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.*;
import com.example.demo.mapper.CategoryMapper;
import com.example.demo.mapper.ExcelImportLockMapper;
import com.example.demo.mapper.TodoMapper;
import com.example.demo.service.TodoService;

@Service
public class TodoExcelService {
	public static final List<String> HEADERS = List.of("ID", "タイトル", "ステータス", "優先度", "カテゴリ", "作成日", "期限日");
	private static final int MAX_ROWS = 1000;
	private static final int MAX_BYTES = 5 * 1024 * 1024;
	private final TodoMapper todos;
	private final CategoryMapper categories;
	private final TodoService todoService;
	private final ExcelImportLockMapper locks;

	public TodoExcelService(TodoMapper todos, CategoryMapper categories, TodoService todoService, ExcelImportLockMapper locks) {
		this.todos = todos;
		this.categories = categories;
		this.todoService = todoService;
		this.locks = locks;
	}

	public ExcelPreview preview(MultipartFile file, Long userId) {
		String filename = file.getOriginalFilename();
		if (file.isEmpty() || file.getSize() > MAX_BYTES || filename == null
				|| !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
			throw new ExcelImportException("5MB以下の.xlsxファイルを選択してください。");
		}
		try (var input = file.getInputStream()) {
			byte[] bytes = input.readNBytes(MAX_BYTES + 1);
			if (bytes.length > MAX_BYTES) throw new ExcelImportException("ファイルは5MB以下にしてください。");
			// Bound expanded XML before the workbook object model is allocated.
			try (var zip = new java.util.zip.ZipInputStream(new ByteArrayInputStream(bytes))) {
				long expanded = 0;
				int entries = 0;
				byte[] buffer = new byte[8192];
				while (zip.getNextEntry() != null) {
					if (++entries > 2000) throw new ExcelImportException("Excel内のファイル数が多すぎます。");
					int read;
					while ((read = zip.read(buffer)) != -1) {
						expanded += read;
						if (expanded > 30L * 1024 * 1024) throw new ExcelImportException("Excelの展開後サイズが30MBを超えています。");
					}
				}
			}
			try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
				if (book.getNumberOfSheets() == 0) throw new ExcelImportException("シートがありません。");
				Sheet sheet = book.getSheetAt(0);
				DataFormatter formatter = new DataFormatter(Locale.JAPAN);
				Map<String, Integer> columns = new HashMap<>();
				int headerRow = -1;
				for (int i = 0; i <= Math.min(sheet.getLastRowNum(), 19); i++) {
					Row row = sheet.getRow(i);
					if (row == null) continue;
					columns.clear();
					for (Cell cell : row) {
						String header = formatter.formatCellValue(cell).replace("▼", "").replace("▲", "").strip();
						if (HEADERS.contains(header)) {
							if (columns.put(header, cell.getColumnIndex()) != null)
								throw new ExcelImportException("見出し「" + header + "」が重複しています。");
						}
					}
					if (columns.keySet().containsAll(HEADERS)) { headerRow = i; break; }
				}
				if (headerRow < 0) throw new ExcelImportException("先頭20行以内に必要な見出しがありません：" + String.join("、", HEADERS));
				if (sheet.getLastRowNum() - headerRow > MAX_ROWS)
					throw new ExcelImportException("1回に取り込めるのは見出しの次から1,000行までです。");
				List<Category> master = categories.findAll();
				Set<DuplicateKey> seen = existingKeys(userId);
				List<ExcelRow> rows = new ArrayList<>();
				for (int i = headerRow + 1; i <= sheet.getLastRowNum(); i++) {
					Row row = sheet.getRow(i);
					if (row == null) continue;
					List<String> values = HEADERS.stream().map(h -> formatter.formatCellValue(row.getCell(columns.get(h))).strip()).toList();
					if (values.stream().allMatch(value -> value != null && value.isEmpty())) continue;
					List<String> errors = new ArrayList<>();
					for (String header : HEADERS) {
						Cell cell = row.getCell(columns.get(header));
						if (cell != null && (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR))
							errors.add(header + "：数式・エラーセルは使用できません");
					}
					Todo todo = new Todo();
					todo.setUserId(userId);
					todo.setTitle(values.get(1));
					if (todo.getTitle().isBlank() || todo.getTitle().length() > 100)
						errors.add("タイトル：1～100文字で入力してください");
					if (!values.get(0).isEmpty() && !values.get(0).matches("[1-9][0-9]*"))
						errors.add("ID：空欄または正の整数にしてください（登録時は自動採番）");
					if (!List.of("未完了", "完了").contains(values.get(2))) errors.add("ステータス：未完了・完了のいずれかを入力してください");
					todo.setCompleted("完了".equals(values.get(2)));
					Priority priority = switch (values.get(3)) { case "高" -> Priority.HIGH; case "中" -> Priority.MEDIUM; case "低" -> Priority.LOW; default -> null; };
					if (priority == null) errors.add("優先度：高・中・低のいずれかを入力してください");
					todo.setPriority(priority);
					String category = values.get(4);
					if (!category.isEmpty() && !category.equals("カテゴリなし")) {
						todo.setCategory(master.stream().filter(c -> c.getName().equals(category)).findFirst().orElse(null));
						if (todo.getCategory() == null) errors.add("カテゴリ：登録済みのカテゴリ名を入力してください");
					}
					todo.setCreatedAt(date(row.getCell(columns.get("作成日")), "作成日", errors, book.isDate1904()));
					LocalDateTime deadline = date(row.getCell(columns.get("期限日")), "期限日", errors, book.isDate1904());
					todo.setDeadline(deadline == null ? null : deadline.toLocalDate());
					if (errors.isEmpty() && !seen.add(key(todo))) errors.add("重複：同じタイトル・カテゴリ・期限日のToDoが登録済み、またはファイル内にあります");
					rows.add(new ExcelRow(i + 1, values, todo, List.copyOf(errors)));
				}
				if (rows.isEmpty()) throw new ExcelImportException("取り込むデータがありません。");
				return new ExcelPreview(UUID.randomUUID().toString(), userId, Instant.now().plusSeconds(1800), List.copyOf(rows));
			}
		} catch (ExcelImportException ex) { throw ex;
		} catch (IOException | RuntimeException ex) {
			throw new ExcelImportException("Excelを読み込めません。破損・暗号化されていない.xlsxファイルを選択してください。");
		}
	}

	private static LocalDateTime date(Cell cell, String label, List<String> errors, boolean date1904) {
		if (cell == null || cell.getCellType() == CellType.BLANK) return null;
		try {
			LocalDateTime value;
			if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)
					&& DateUtil.isValidExcelDate(cell.getNumericCellValue())) {
				value = DateUtil.getLocalDateTime(cell.getNumericCellValue(), date1904);
			} else if (cell.getCellType() == CellType.STRING) {
				String text = cell.getStringCellValue().strip();
				if (text.isEmpty()) return null;
				text = text.replace('/', '-');
				try { value = LocalDate.parse(text, DateTimeFormatter.ofPattern("uuuu-M-d").withResolverStyle(ResolverStyle.STRICT)).atStartOfDay(); }
				catch (DateTimeParseException ex) { value = LocalDateTime.parse(text.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
			} else throw new IllegalArgumentException();
			if (value.getYear() < 1900 || value.getYear() > 9999) throw new IllegalArgumentException();
			return value;
		} catch (RuntimeException ex) {
			errors.add(label + "：Excelの日付セル、yyyy-MM-dd または yyyy/MM/dd で入力してください");
			return null;
		}
	}

	// Serializes imports for a user across sessions, including the duplicate recheck and inserts.
	@Transactional(rollbackFor = Exception.class)
	public ExcelImportResult commit(ExcelPreview preview, Long userId) {
		if (!userId.equals(preview.userId()) || Instant.now().isAfter(preview.expiresAt()))
			throw new ExcelImportException("プレビューの有効期限が切れました。ファイルを選び直してください。");
		if (locks.lockUser(userId) == null) throw new ExcelImportException("ユーザーを確認できません。");
		Set<DuplicateKey> seen = existingKeys(userId);
		Set<Long> categoryIds = new HashSet<>();
		categories.findAll().forEach(c -> categoryIds.add(c.getId()));
		List<String> errors = new ArrayList<>();
		int registered = 0;
		for (ExcelRow row : preview.rows()) {
			if (!row.isValid()) { errors.add(row.number() + "行目：" + String.join(" / ", row.errors())); continue; }
			Todo todo = row.todo();
			if (todo.getCategory() != null && !categoryIds.contains(todo.getCategory().getId())) {
				errors.add(row.number() + "行目：カテゴリが削除されています"); continue;
			}
			if (!seen.add(key(todo))) { errors.add(row.number() + "行目：重複のため登録しませんでした"); continue; }
			todo.setId(null);
			todo.setUserId(userId);
			todoService.register(todo);
			registered++;
		}
		return new ExcelImportResult(registered, List.copyOf(errors));
	}

	private Set<DuplicateKey> existingKeys(Long userId) {
		Set<DuplicateKey> result = new HashSet<>();
		todos.findAll(userId, "createdAt", "desc").forEach(t -> result.add(key(t)));
		return result;
	}
	private record DuplicateKey(String title, Long categoryId, LocalDate deadline) { }
	private static DuplicateKey key(Todo todo) {
		return new DuplicateKey(todo.getTitle().strip(), todo.getCategory() == null ? null : todo.getCategory().getId(), todo.getDeadline());
	}

	public byte[] export(Long scopeUserId, String keyword, Long categoryId, String sort, String direction) throws IOException {
		String safeSort = List.of("title", "completed", "priority", "deadline", "createdAt").contains(sort) ? sort : "createdAt";
		return workbook(todos.findForExport(keyword == null || keyword.isBlank() ? null : keyword.strip(), categoryId, scopeUserId,
				safeSort, "asc".equalsIgnoreCase(direction) ? "asc" : "desc"), false);
	}
	public byte[] template() throws IOException { return workbook(List.of(), true); }

	private byte[] workbook(List<Todo> data, boolean template) throws IOException {
		try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			Sheet sheet = book.createSheet("ToDo");
			CellStyle heading = book.createCellStyle();
			heading.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
			heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
			Font font = book.createFont(); font.setBold(true); heading.setFont(font);
			Row header = sheet.createRow(0);
			for (int i = 0; i < HEADERS.size(); i++) { Cell cell = header.createCell(i); cell.setCellValue(HEADERS.get(i)); cell.setCellStyle(heading); sheet.setColumnWidth(i, (i == 1 ? 40 : 22) * 256); }
			sheet.createFreezePane(0, 1);
			CellStyle date = book.createCellStyle(); date.setDataFormat(book.createDataFormat().getFormat("yyyy-mm-dd"));
			CellStyle timestamp = book.createCellStyle(); timestamp.setDataFormat(book.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss"));
			for (Todo todo : data) {
				Row row = sheet.createRow(sheet.getLastRowNum() + 1);
				row.createCell(0).setCellValue(todo.getId().toString());
				row.createCell(1).setCellValue(todo.getTitle());
				row.createCell(2).setCellValue(todo.isCompleted() ? "完了" : "未完了");
				row.createCell(3).setCellValue(todo.getPriority().getDisplayName());
				row.createCell(4).setCellValue(todo.getCategory() == null ? "" : todo.getCategory().getName());
				if (todo.getCreatedAt() != null) { Cell cell = row.createCell(5); cell.setCellValue(todo.getCreatedAt()); cell.setCellStyle(timestamp); }
				if (todo.getDeadline() != null) { Cell cell = row.createCell(6); cell.setCellValue(todo.getDeadline()); cell.setCellStyle(date); }
			}
			if (template) {
				for (int r = 1; r <= MAX_ROWS; r++) { Row row = sheet.createRow(r); row.createCell(5).setCellStyle(date); row.createCell(6).setCellStyle(date); }
				validation(sheet, 2, new String[] {"未完了", "完了"});
				validation(sheet, 3, new String[] {"高", "中", "低"});
				List<Category> master = categories.findAll();
				if (!master.isEmpty()) {
					Sheet choices = book.createSheet("カテゴリ一覧");
					for (int i = 0; i < master.size(); i++) choices.createRow(i).createCell(0).setCellValue(master.get(i).getName());
					Name name = book.createName(); name.setNameName("TodoCategories"); name.setRefersToFormula("'カテゴリ一覧'!$A$1:$A$" + master.size());
					var helper = sheet.getDataValidationHelper();
					var rule = helper.createValidation(helper.createFormulaListConstraint("TodoCategories"), new CellRangeAddressList(1, MAX_ROWS, 4, 4));
					rule.setShowErrorBox(true); sheet.addValidationData(rule);
				}
				Sheet help = book.createSheet("入力ガイド");
				String[] instructions = {"タイトル・ステータス・優先度は必須です。", "IDは空欄で構いません。値があっても新しいIDを自動採番します。",
					"カテゴリは登録済みの名前、空欄はカテゴリなし。", "作成日・期限日：Excelの日付セル、yyyy-MM-dd または yyyy/MM/dd。",
					"作成日が空欄なら登録日時、期限日が空欄なら未設定です。", "同じユーザーのタイトル・カテゴリ・期限日が一致する行は重複として除外します。",
					"最初のシートのみ読み込みます。最大1,000行・5MB。数式は使用できません。", "プレビューで確認し、正常行だけ登録します。既存データの更新・削除はしません。"};
				for (int i = 0; i < instructions.length; i++) help.createRow(i).createCell(0).setCellValue(instructions[i]);
				help.setColumnWidth(0, 110 * 256);
			}
			book.write(output); return output.toByteArray();
		}
	}
	private static void validation(Sheet sheet, int column, String[] options) {
		var helper = sheet.getDataValidationHelper();
		var rule = helper.createValidation(helper.createExplicitListConstraint(options), new CellRangeAddressList(1, MAX_ROWS, column, column));
		rule.setShowErrorBox(true); sheet.addValidationData(rule);
	}
}
