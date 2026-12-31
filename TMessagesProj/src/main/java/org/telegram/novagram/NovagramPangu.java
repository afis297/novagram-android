package org.telegram.novagram;

import java.util.ArrayList;
import java.util.regex.Pattern;

/** CJK / Latin spacing, ported from the desktop client (Nagram Pangu). */
public final class NovagramPangu {
    private NovagramPangu() {}

    private static final String CJK = "[\\u3040-\\u309F\\u30A0-\\u30FF\\u31F0-\\u31FF\\u3100-\\u312F\\u31A0-\\u31BF\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF]";
    private static final String ANS = "[a-z0-9`~!$%^&*\\-_+=|\\\\;:,.\\/?]";
    private static final String ANS_NO_PUNCT = "[a-z0-9`~@$%^&*\\-_+=|\\\\/]";

    private static Pattern rx(String pattern) {
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static final Pattern HAS_CJK = rx(CJK);
    private static final Pattern CJK_ANS = rx("(" + CJK + ")(" + ANS_NO_PUNCT + ")");
    private static final Pattern ANS_CJK = rx("(" + ANS + ")(" + CJK + ")");
    private static final Pattern CJK_QUOTE = rx("(" + CJK + ")([\"'])");
    private static final Pattern QUOTE_CJK = rx("([\"'])(" + CJK + ")");
    private static final Pattern FIX_QUOTE = rx("([\"'])(\\s*)(.+?)(\\s*)([\"'])");
    private static final Pattern CJK_BRACKET_CJK = rx("(" + CJK + ")([\\({\\[]+(.*?)[\\)}\\]]+)(" + CJK + ")");
    private static final Pattern CJK_BRACKET = rx("(" + CJK + ")([\\(\\){}\\[\\]<>])");
    private static final Pattern BRACKET_CJK = rx("([\\(\\){}\\[\\]<>])(" + CJK + ")");
    private static final Pattern FIX_BRACKET = rx("([(\\({\\[)]+)(\\s*)(.+?)(\\s*)([\\)}\\]]+)");
    private static final Pattern CJK_HASH = rx("(" + CJK + ")(#(\\S+))");
    private static final Pattern HASH_CJK = rx("((\\S+)#)(" + CJK + ")");

    private static String rep(String text, Pattern pattern, String replacement) {
        return pattern.matcher(text).replaceAll(replacement);
    }

    private static String cook(String input) {
        String result = rep(input, CJK_QUOTE, "$1 $2");
        result = rep(result, QUOTE_CJK, "$1 $2");
        result = rep(result, FIX_QUOTE, "$1$3$5");

        String before = result;
        String brackets = rep(result, CJK_BRACKET_CJK, "$1 $2 $4");
        result = brackets;
        if (before.equals(brackets)) {
            result = rep(result, CJK_BRACKET, "$1 $2");
            result = rep(result, BRACKET_CJK, "$1 $2");
        }
        result = rep(result, FIX_BRACKET, "$1$3$5");
        result = rep(result, CJK_HASH, "$1 $2");
        result = rep(result, HASH_CJK, "$1 $3");
        result = rep(result, CJK_ANS, "$1 $2");
        result = rep(result, ANS_CJK, "$1 $2");
        return result;
    }

    private static boolean isCombiningMark(char ch) {
        int type = Character.getType(ch);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static boolean isCjkChar(char ch) {
        return (ch >= '\u3040' && ch <= '\u309F')
                || (ch >= '\u30A0' && ch <= '\u30FF')
                || (ch >= '\u31F0' && ch <= '\u31FF')
                || (ch >= '\u3100' && ch <= '\u312F')
                || (ch >= '\u31A0' && ch <= '\u31BF')
                || (ch >= '\u3400' && ch <= '\u4DBF')
                || (ch >= '\u4E00' && ch <= '\u9FFF')
                || (ch >= '\uF900' && ch <= '\uFAFF');
    }

    public static String stripZalgo(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        final int maxMarks = 2;
        StringBuilder out = null;
        int marks = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (isCombiningMark(ch)) {
                if (marks < maxMarks) {
                    if (out != null) out.append(ch);
                    marks++;
                } else if (out == null) {
                    out = new StringBuilder(text.length());
                    out.append(text, 0, i);
                }
            } else {
                marks = 0;
                if (out != null) out.append(ch);
            }
        }
        return out != null ? out.toString() : text;
    }

    public static String filterIncoming(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = NovagramConfig.zalgoFilter ? stripZalgo(text) : text;
        if (NovagramConfig.panguOnReceive) {
            result = spacing(result);
        }
        return result;
    }

    public static String spacing(String text) {
        if (text == null || text.isEmpty() || !HAS_CJK.matcher(text).find()) {
            return text;
        }
        if (!text.contains("://")) {
            return cook(text);
        }
        ArrayList<String> parts = new ArrayList<>();
        int offset;
        int from = 0;
        while ((offset = text.indexOf("://", from)) >= 0) {
            int start = offset;
            while (start > 0) {
                char prev = text.charAt(start - 1);
                if (Character.isWhitespace(prev) || isCjkChar(prev)) {
                    break;
                }
                start--;
            }
            int end = offset + 3;
            while (end < text.length()) {
                char next = text.charAt(end);
                if (Character.isWhitespace(next) || isCjkChar(next)) {
                    break;
                }
                end++;
            }
            if (start > from) {
                parts.add(text.substring(from, start));
            }
            parts.add("");
            parts.add(text.substring(start, end));
            from = end;
        }
        if (from < text.length()) {
            parts.add(text.substring(from));
        }
        if (parts.isEmpty()) {
            return cook(text);
        }
        StringBuilder result = new StringBuilder();
        boolean nextIsUrl = false;
        boolean afterUrl = false;
        for (String part : parts) {
            if (nextIsUrl) {
                if (result.length() > 0 && isCjkChar(result.charAt(result.length() - 1))) {
                    result.append(' ');
                }
                result.append(part);
                nextIsUrl = false;
                afterUrl = true;
            } else if (part.isEmpty()) {
                nextIsUrl = true;
            } else {
                String cooked = cook(part);
                if (afterUrl && cooked.length() > 0 && isCjkChar(cooked.charAt(0))) {
                    result.append(' ');
                }
                result.append(cooked);
                afterUrl = false;
            }
        }
        return result.toString();
    }
}
