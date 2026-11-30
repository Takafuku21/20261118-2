package com.example.demo;

import com.example.demo.excel.*;
import com.example.demo.mapper.TodoMapper;
import com.example.demo.service.VirusScanner;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:exceltest;DB_CLOSE_DELAY=-1", "app.file-storage-dir=target/excel-test-uploads"})
@AutoConfigureMockMvc
class TodoExcelTests {
	@Autowired TodoExcelService excel;
	@Autowired JdbcTemplate jdbc;
	@Autowired TodoMapper todos;
	@Autowired MockMvc mvc;
	@MockitoBean VirusScanner virusScanner;
	Long userId;
	AuthenticatedUser principal;

	@BeforeEach void setup() {
		jdbc.update("DELETE FROM todos");
		jdbc.update("DELETE FROM todo_history");
		jdbc.update("DELETE FROM audit_logs");
		jdbc.update("DELETE FROM users");
		jdbc.update("INSERT INTO users (username,password,role) VALUES ('excel-test','unused','USER')");
		userId = jdbc.queryForObject("SELECT id FROM users WHERE username='excel-test'", Long.class);
		UserAccount account = new UserAccount(); account.setId(userId); account.setUsername("excel-test"); account.setPassword("unused"); account.setRole("USER");
		principal = new AuthenticatedUser(account, "ROLE_USER");
	}

	@Test void previewAndCommitPreserveExistingRowsAndUseGeneratedIds() throws Exception {
		Todo existing = new Todo(); existing.setUserId(userId); existing.setTitle("existing"); todos.insert(existing);
		byte[] file = workbook(new String[][] {
			{"99999", "new task", "完了", "高", "仕事", "2026/11/30", "2026-12-11"},
			{"", "second task", "未完了", "中", "", "", ""}
		}, true);
		ExcelPreview preview = preview(file);
		assertEquals(2, preview.getValidCount());
		assertEquals(3, preview.rows().get(0).number()); // Supplied format starts at B2.
		assertEquals(1, count());
		ExcelImportResult result = excel.commit(preview, userId);
		assertEquals(2, result.registered()); assertEquals(0, result.getErrorCount()); assertEquals(3, count());
		Todo imported = todos.findAll(userId, "title", "asc").stream().filter(t -> t.getTitle().equals("new task")).findFirst().orElseThrow();
		assertNotEquals(99999L, imported.getId()); assertTrue(imported.isCompleted());
		assertEquals(Priority.HIGH, imported.getPriority()); assertEquals("仕事", imported.getCategory().getName());
		assertEquals(LocalDate.of(2026,11,30), imported.getCreatedAt().toLocalDate());
		assertEquals(LocalDate.of(2026,12,11), imported.getDeadline());
		assertEquals("existing", todos.findById(existing.getId()).getTitle());
		assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM todo_history", Integer.class));
	}

	@Test void validationReportsActualRowsAndImportsOnlyValidRows() throws Exception {
		ExcelPreview p = preview(workbook(new String[][] {
			{"", "valid", "未完了", "中", "", "", ""},
			{"", "", "不明", "最高", "unknown", "2026-02-30", "invalid"},
			{"", "valid", "完了", "低", "", "", ""}
		}, false));
		assertEquals(1, p.getValidCount()); assertEquals(2, p.getErrorCount());
		assertEquals(3, p.rows().get(1).number()); assertEquals(6, p.rows().get(1).errors().size());
		ExcelImportResult result = excel.commit(p, userId);
		assertEquals(1, result.registered()); assertEquals(2, result.getErrorCount());
		assertTrue(result.errors().get(0).startsWith("3行目"));
	}

	@Test void repeatAndConcurrentImportsDoNotDuplicate() throws Exception {
		byte[] bytes = workbook(new String[][] {{"", "same", "未完了", "中", "", "", ""}}, false);
		ExcelPreview first = preview(bytes), second = preview(bytes);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			Future<ExcelImportResult> a = executor.submit(() -> excel.commit(first, userId));
			Future<ExcelImportResult> b = executor.submit(() -> excel.commit(second, userId));
			assertEquals(1, a.get(20, TimeUnit.SECONDS).registered() + b.get(20, TimeUnit.SECONDS).registered());
		} finally { executor.shutdownNow(); }
		assertEquals(1, count()); assertEquals(1, preview(bytes).getErrorCount());
	}

	@Test void sessionPreviewRequiresConfirmationAndCannotBeReused() throws Exception {
		MockHttpSession session = new MockHttpSession();
		mvc.perform(multipart("/todo/excel/preview").file(upload(workbook(new String[][] {{"", "web task", "未完了", "低", "", "", ""}}, false)))
				.session(session).with(user(principal)).with(csrf())).andExpect(redirectedUrl("/todo/excel/preview"));
		assertEquals(0, count());
		var response = mvc.perform(get("/todo/excel/preview").session(session).with(user(principal)))
				.andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("web task"))).andReturn();
		ExcelPreview preview = (ExcelPreview) response.getModelAndView().getModel().get("preview");
		var committed = mvc.perform(post("/todo/excel/import").session(session).with(user(principal)).with(csrf()).param("token", preview.token()))
				.andExpect(redirectedUrl("/todo/excel/result")).andReturn();
		mvc.perform(get("/todo/excel/result").with(user(principal)).flashAttrs(committed.getFlashMap()))
				.andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("登録件数")));
		mvc.perform(post("/todo/excel/import").session(session).with(user(principal)).with(csrf()).param("token", preview.token()))
				.andExpect(redirectedUrl("/todo/excel/import"));
		assertEquals(1, count());
	}

	@Test void exportRespectsOwnershipFiltersAndOutputsAllPages() throws Exception {
		for (int i = 0; i < 12; i++) { Todo t = new Todo(); t.setUserId(userId); t.setTitle("export " + i); todos.insert(t); }
		jdbc.update("INSERT INTO users (username,password,role) VALUES ('other','unused','USER')");
		Long other = jdbc.queryForObject("SELECT id FROM users WHERE username='other'", Long.class);
		Todo hidden = new Todo(); hidden.setUserId(other); hidden.setTitle("secret"); todos.insert(hidden);
		byte[] bytes = mvc.perform(get("/todo/excel/export").with(user(principal)).param("sort","title").param("direction","asc"))
				.andExpect(status().isOk()).andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("todo.xlsx"))).andReturn().getResponse().getContentAsByteArray();
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
			assertEquals(12, book.getSheetAt(0).getLastRowNum());
			assertEquals("export 0", book.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
		}
		assertEquals(12, preview(bytes).getErrorCount()); // Reimport does not duplicate exported rows.
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(excel.export(userId,"export 11",null,"title","asc")))) { assertEquals(1, book.getSheetAt(0).getLastRowNum()); }
	}

	@Test void templateHasSevenColumnsAndCanBeFilledAndImported() throws Exception {
		byte[] template = mvc.perform(get("/todo/excel/template").with(user(principal))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(template)); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			var sheet = book.getSheetAt(0); assertEquals(7, sheet.getRow(0).getLastCellNum());
			assertEquals(3, sheet.getDataValidations().size());
			var row = sheet.getRow(1); row.createCell(1).setCellValue("=literal title"); row.createCell(2).setCellValue("未完了"); row.createCell(3).setCellValue("中");
			row.getCell(6).setCellValue(LocalDate.of(2026,12,15));
			book.write(output);
			ExcelPreview p = preview(output.toByteArray()); assertEquals(1, p.getValidCount());
			assertEquals(LocalDate.of(2026,12,15), p.rows().get(0).todo().getDeadline());
			excel.commit(p,userId);
		}
		try (XSSFWorkbook exported = new XSSFWorkbook(new ByteArrayInputStream(excel.export(userId,null,null,"title","asc")))) {
			assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, exported.getSheetAt(0).getRow(1).getCell(1).getCellType());
		}
	}

	@Test void invalidFilesFormulasAndOversizedRowCountsAreRejected() throws Exception {
		assertThrows(ExcelImportException.class, () -> excel.preview(new MockMultipartFile("file","bad.xlsx","application/octet-stream",new byte[]{1,2,3}),userId));
		assertThrows(ExcelImportException.class, () -> excel.preview(new MockMultipartFile("file","bad.xls","application/octet-stream",new byte[]{1}),userId));
		try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(workbook(new String[][] {{"","formula","未完了","中","","",""}},false))); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			book.getSheetAt(0).getRow(1).getCell(1).setCellFormula("1+1"); book.write(out);
			assertTrue(preview(out.toByteArray()).rows().get(0).errors().stream().anyMatch(e -> e.contains("数式")));
			book.getSheetAt(0).createRow(1001).createCell(1).setCellValue("too many"); out.reset(); book.write(out);
			assertThrows(ExcelImportException.class, () -> preview(out.toByteArray()));
		}
	}

	@Test void expiresAndRejectsOtherUsersAndRequiresCsrf() throws Exception {
		ExcelPreview p = preview(workbook(new String[][] {{"","task","未完了","中","","",""}},false));
		assertThrows(ExcelImportException.class, () -> excel.commit(new ExcelPreview(p.token(),userId,Instant.now().minusSeconds(1),p.rows()),userId));
		assertThrows(ExcelImportException.class, () -> excel.commit(p,userId+1));
		mvc.perform(post("/todo/excel/import").with(user(principal)).param("token",p.token())).andExpect(status().isForbidden());
		mvc.perform(get("/todo/excel/export")).andExpect(status().is3xxRedirection());
		assertEquals(0,count());
	}

	@Test void databaseFailureRollsBackTheWholeBatch() throws Exception {
		Todo existing = new Todo(); existing.setUserId(userId); existing.setTitle("keep me"); todos.insert(existing);
		ExcelPreview p = preview(workbook(new String[][] {
			{"","first","未完了","中","","",""},
			{"","force-fail","未完了","中","","",""}
		},false));
		jdbc.execute("ALTER TABLE todo_history ADD CONSTRAINT excel_test_failure CHECK (title <> 'force-fail')");
		try {
			assertThrows(RuntimeException.class, () -> excel.commit(p,userId));
			assertEquals(1,count()); assertEquals("keep me",todos.findById(existing.getId()).getTitle());
			assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM todo_history",Integer.class));
		} finally { jdbc.execute("ALTER TABLE todo_history DROP CONSTRAINT excel_test_failure"); }
	}

	@Test void listAndUploadPageExposeExcelActions() throws Exception {
		mvc.perform(get("/todo").with(user(principal))).andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Excelインポート")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Excelエクスポート")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("テンプレートダウンロード")));
		mvc.perform(get("/todo/excel/import").with(user(principal))).andExpect(status().isOk());
		mvc.perform(multipart("/todo/excel/preview").file(new MockMultipartFile("file","broken.xlsx","application/octet-stream",new byte[]{1}))
				.with(user(principal)).with(csrf())).andExpect(redirectedUrl("/todo/excel/import")).andExpect(flash().attributeExists("errorMessage"));
	}

	@Test void suppliedWorkbookIsRecognized() throws Exception {
		String sample = System.getProperty("todo.excel.sample");
		Assumptions.assumeTrue(sample != null);
		ExcelPreview preview = preview(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(sample)));
		assertEquals(2, preview.getValidCount());
		assertEquals(3, preview.rows().get(0).number());
		assertEquals("説明会に行く", preview.rows().get(0).todo().getTitle());
		assertEquals(1, preview.getErrorCount()); // Row 5 has defaults but no required title/status.
	}

	private int count() { return jdbc.queryForObject("SELECT COUNT(*) FROM todos",Integer.class); }
	private ExcelPreview preview(byte[] bytes) { return excel.preview(upload(bytes), userId); }
	private MockMultipartFile upload(byte[] bytes) { return new MockMultipartFile("file","todos.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",bytes); }
	private static byte[] workbook(String[][] rows, boolean offset) throws Exception {
		try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			var sheet = book.createSheet("ToDo"); int start = offset ? 1 : 0;
			var header = sheet.createRow(start);
			for (int c=0;c<7;c++) header.createCell(c+start).setCellValue(TodoExcelService.HEADERS.get(c) + (offset && c==5 ? " ▼" : ""));
			for (int r=0;r<rows.length;r++) { var row = sheet.createRow(start+r+1); for(int c=0;c<7;c++) row.createCell(c+start).setCellValue(rows[r][c]); }
			book.write(out); return out.toByteArray();
		}
	}
}
