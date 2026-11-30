package com.example.demo.excel;

import java.io.IOException;
import java.time.Instant;

import com.example.demo.AuthenticatedUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/todo/excel")
public class TodoExcelController {
	private static final String PREVIEW = TodoExcelController.class.getName() + ".preview";
	private final TodoExcelService excel;
	private final MessageSource messageSource;
	public TodoExcelController(TodoExcelService excel, MessageSource messageSource) {
		this.excel = excel;
		this.messageSource = messageSource;
	}

	@GetMapping("/import")
	public String form() { return "todo/excel-import"; }

	@PostMapping("/preview")
	public String preview(@RequestParam("file") MultipartFile file, @AuthenticationPrincipal AuthenticatedUser user,
			HttpSession session, RedirectAttributes redirect) {
		synchronized (session) {
			session.removeAttribute(PREVIEW);
			try { session.setAttribute(PREVIEW, excel.preview(file, user.getId())); }
			catch (ExcelImportException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); return "redirect:/todo/excel/import"; }
		}
		return "redirect:/todo/excel/preview";
	}

	@GetMapping("/preview")
	public String showPreview(HttpSession session, @AuthenticationPrincipal AuthenticatedUser user, Model model, RedirectAttributes redirect) {
		ExcelPreview preview = (ExcelPreview) session.getAttribute(PREVIEW);
		if (preview == null || !preview.userId().equals(user.getId()) || Instant.now().isAfter(preview.expiresAt())) {
			redirect.addFlashAttribute("errorMessage", message("excel.error.previewExpired"));
			return "redirect:/todo/excel/import";
		}
		model.addAttribute("preview", preview);
		return "todo/excel-preview";
	}

	@PostMapping("/import")
	public String commit(@RequestParam String token, HttpSession session, @AuthenticationPrincipal AuthenticatedUser user, RedirectAttributes redirect) {
		ExcelPreview preview;
		synchronized (session) {
			preview = (ExcelPreview) session.getAttribute(PREVIEW);
			if (preview == null || !preview.token().equals(token) || !preview.userId().equals(user.getId())) {
				redirect.addFlashAttribute("errorMessage", message("excel.error.previewInvalid"));
				return "redirect:/todo/excel/import";
			}
			session.removeAttribute(PREVIEW); // A confirmation token can be used only once.
		}
		try { redirect.addFlashAttribute("result", excel.commit(preview, user.getId())); }
		catch (ExcelImportException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); return "redirect:/todo/excel/import"; }
		return "redirect:/todo/excel/result";
	}

	@GetMapping("/result")
	public String result(Model model) { return model.containsAttribute("result") ? "todo/excel-result" : "redirect:/todo"; }

	@GetMapping("/export")
	public ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthenticatedUser user,
			@RequestParam(required = false) String keyword, @RequestParam(required = false) Long categoryId,
			@RequestParam(defaultValue = "createdAt") String sort, @RequestParam(defaultValue = "desc") String direction) throws IOException {
		Long scope = user.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())) ? null : user.getId();
		return download(excel.export(scope, keyword, categoryId, sort, direction), "todo.xlsx");
	}

	@GetMapping("/template")
	public ResponseEntity<byte[]> template() throws IOException { return download(excel.template(), "todo-template.xlsx"); }

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public String tooLarge(RedirectAttributes redirect) {
		redirect.addFlashAttribute("errorMessage", message("excel.error.fileTooLarge"));
		return "redirect:/todo/excel/import";
	}

	private static ResponseEntity<byte[]> download(byte[] content, String filename) {
		return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.cacheControl(CacheControl.noStore())
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
				.body(content);
	}

	private String message(String code, Object... arguments) {
		return messageSource.getMessage(code, arguments, LocaleContextHolder.getLocale());
	}
}
