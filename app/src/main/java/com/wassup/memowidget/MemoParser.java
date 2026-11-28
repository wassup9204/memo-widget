package com.wassup.memowidget;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 사무실로 온 메모를 관리번호·건물명·연락처 등으로 나눔.
 * 예) "413-3942(정기1) 유초현장입니다. 검사일정 빨리 잡아주세요 010-2737-7157"
 */
public class MemoParser {
    public static final String[] TYPES = {"일정 추가", "날짜·시간 변경", "일정 취소", "기타 문의"};

    private static final Pattern PHONE = Pattern.compile("(01[016789]|0\\d{1,2})[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}");
    private static final Pattern MG = Pattern.compile("(\\d{3,4})\\s*-\\s*(\\d{3,5})");
    private static final Pattern STOP = Pattern.compile(
            "입니다|이에요|예요|인데요|일정|검사|유초|유효|긴급|배정|날짜|시간|변경|취소|희망|연락|부탁|요청|문의|정기|수시"
                    + "|관리소장|관리실|관리사무소|소장|담당|[(\\[]|\\d{1,2}\\s*[/월]\\s*|오늘|내일|모레|다음\\s*주|이번\\s*주|오전|오후");
    private static final Pattern KIND = Pattern.compile("[(\\[]([^)\\]]{1,12})[)\\]]");
    private static final Pattern URGENT = Pattern.compile("유초|유효\\s*기간\\s*초과|긴급|급히|급하|빨리|오늘\\s*중");
    private static final Pattern DATE = Pattern.compile(
            "\\d{1,2}\\s*/\\s*\\d{1,2}|\\d{1,2}\\s*월(?:\\s*\\d{1,2}\\s*일)?(?:\\s*(?:초|중순|말))?|오늘|내일|모레|(?:이번|다음)\\s*주(?:\\s*[월화수목금토일]요일)?");
    private static final String TM = "(?:(?:오전|오후)\\s*)?\\d{1,2}\\s*(?:시(?:\\s*반|\\s*\\d{1,2}\\s*분)?|:\\d{2})";
    private static final Pattern TIME = Pattern.compile(
            TM + "(?:\\s*[~\\-]\\s*" + TM + ")?|(?:오전|오후|점심|저녁)(?=\\s|$|중|에|으로|로)");

    /** 여러 줄 붙여넣기 → 메모 단위로 나눔. 관리번호가 있거나 앞 메모에 이미 연락처가 나왔으면 새 메모. */
    public static List<String> split(String text) {
        List<String> out = new ArrayList<>();
        boolean hadPhone = false;
        for (String line : text.split("\n")) {
            String l = line.trim();
            if (l.isEmpty()) continue;
            boolean hasMg = MG.matcher(PHONE.matcher(l).replaceAll(" ")).find();
            if (hasMg || out.isEmpty() || hadPhone) {
                out.add(l);
                hadPhone = false;
            } else {
                out.set(out.size() - 1, out.get(out.size() - 1) + " " + l);
            }
            if (PHONE.matcher(l).find()) hadPhone = true;
        }
        return out;
    }

    public static Task parse(String raw) {
        Task t = new Task();
        t.raw = raw.trim();

        List<String> phones = new ArrayList<>();
        Matcher pm = PHONE.matcher(raw);
        while (pm.find()) phones.add(pm.group());
        String rest = raw;
        for (String p : phones) rest = rest.replace(p, " ");

        Matcher mm = MG.matcher(rest);
        String mtxt = null;
        if (mm.find()) {
            t.mgmt = mm.group(1) + "-" + mm.group(2);
            mtxt = mm.group();
        }

        // 건물명: 관리번호 앞 글자가 있으면 그것, 없으면 관리번호 뒤 첫 구절
        String b;
        if (mtxt != null) {
            int i = rest.indexOf(mtxt);
            b = headName(rest.substring(0, i));
            if (b.length() < 2) b = headName(rest.substring(i + mtxt.length()));
        } else {
            b = headName(rest);
        }
        if (b.length() < 2 || b.length() > 30) b = "";
        t.building = b;

        if (mtxt != null) rest = replaceOnce(rest, mtxt);
        if (!b.isEmpty()) rest = replaceOnce(rest, b);

        Matcher km = KIND.matcher(rest);
        if (km.find()) {
            t.kind = km.group(1).trim();
            rest = replaceOnce(rest, km.group());
        }

        t.urgent = URGENT.matcher(raw).find();
        if (raw.contains("취소")) t.type = TYPES[2];
        else if (Pattern.compile("변경|바꿔|바꾸|미뤄|미루|연기|당겨|옮겨|조정").matcher(raw).find()) t.type = TYPES[1];
        else if (t.urgent || Pattern.compile("잡아|추가|넣어|요청|배정").matcher(raw).find()) t.type = TYPES[0];
        else t.type = TYPES[3];

        List<String> dates = new ArrayList<>(), times = new ArrayList<>();
        Matcher dm = DATE.matcher(rest);
        while (dm.find()) dates.add(dm.group().replaceAll("\\s+", ""));
        Matcher tm = TIME.matcher(rest);
        while (tm.find()) times.add(tm.group().replaceAll("\\s+", ""));
        String w = String.join(", ", dates);
        String tt = String.join(", ", times);
        t.wish = (w + " " + tt).trim();

        t.note = rest.replaceAll("\\s+", " ").replaceAll("^[\\s.,\\-–]+|[\\s.,\\-–]+$", "");

        List<String> fp = new ArrayList<>();
        for (String p : phones) fp.add(fmtPhone(p));
        t.phone = String.join(", ", fp);
        return t;
    }

    private static String headName(String seg) {
        Matcher m = STOP.matcher(seg);
        String s = m.find() ? seg.substring(0, m.start()) : seg;
        s = s.replaceAll("^[\\s\\-–:·,.]+|[\\s\\-–:·,.]+$", "");
        s = s.replaceAll("(현장|에서|은|는)$", "");
        return s.trim();
    }

    private static String replaceOnce(String s, String what) {
        int i = s.indexOf(what);
        return i < 0 ? s : s.substring(0, i) + " " + s.substring(i + what.length());
    }

    public static String fmtPhone(String p) {
        String d = p.replaceAll("\\D", "");
        if (d.length() < 9) return p.trim();
        String last = d.substring(d.length() - 4);
        if (d.length() == 11) return d.substring(0, 3) + "-" + d.substring(3, 7) + "-" + last;
        if (d.startsWith("02")) return "02-" + d.substring(2, d.length() - 4) + "-" + last;
        return d.substring(0, 3) + "-" + d.substring(3, d.length() - 4) + "-" + last;
    }
}
