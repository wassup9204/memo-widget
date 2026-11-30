package com.wassup.memowidget;

/** Firebase 연결 정보 (공개되어도 되는 값. 실제 보호는 Firestore 보안 규칙 + 로그인). */
public class Config {
    public static final String API_KEY = "AIzaSyDdybVVdVO0xABJrxA9qFtyU6IRlUgJz70";
    public static final String PROJECT_ID = "memo-widget-edc38";

    public static boolean ready() {
        return !API_KEY.startsWith("TODO") && !PROJECT_ID.startsWith("TODO");
    }
}
