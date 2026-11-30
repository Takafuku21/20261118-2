package com.example.demo.service;

import java.io.IOException;

public class VirusScanUnavailableException extends IOException {

	public VirusScanUnavailableException(IOException cause) {
		super("ウイルス検査サービスに接続できないか、検査に失敗しました。サービスの起動状態を確認して再度お試しください。", cause);
	}
}
