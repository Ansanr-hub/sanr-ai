package com.ansanr.ai;

import java.util.Locale;

/**
 * 安全的算术表达式计算器（递归下降）。
 * 支持 + - * / % ^ 括号、小数、负数、优先级。绝不执行任意代码。
 * 只接受数字和运算符，其它字符一律拒绝。
 */
public final class Calculator {

    private final String src;
    private int pos;

    private Calculator(String src) {
        this.src = src;
    }

    /** 中文数字 → 阿拉伯数字（支持 零一二三四五六七八九十百千，含"十"开头缩写如十五=15）。 */
    private static final String[] CN_DIGITS = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};

    /** 把中文算式转成可解析的符号算式：1加1→1+1、五减三→5-3、十乘二→10*2。 */
    private static String normalizeChinese(String s) {
        // 中文运算符（长的在前）
        s = s.replace("加上", "+").replace("加", "+")
                .replace("减去", "-").replace("减", "-")
                .replace("乘以", "*").replace("乘", "*")
                .replace("除以", "/").replace("除", "/");
        // 常见前缀/后缀
        s = s.replace("帮我算一下", "").replace("算一下", "").replace("帮我算", "")
                .replace("计算", "").replace("请问", "")
                .replace("等于几", "").replace("等于多少", "").replace("等于", "")
                .replace("多少", "").replace("？", "").replace("?", "")
                .replace("呢", "").replace("呀", "").replace("啊", "")
                .replace("吧", "").replace("嘛", "").replace("哦", "").replace("哈", "");
        // 中文数字（先处理"十/百/千"组合，再处理单字）
        s = cnNumberToDigits(s);
        return s;
    }

    /**
     * 把中文数字串转成阿拉伯数字（正确处理 十五=15、二十五=25、一百二十三=123）。
     * 算法：逐字扫描，数字先暂存；遇到"十/百/千"把暂存数字×单位累加；结尾加剩余暂存。
     */
    private static String cnNumberToDigits(String s) {
        if (!s.matches(".*[零一二三四五六七八九十百千两].*")) {
            return s;
        }
        StringBuilder out = new StringBuilder();
        int digit = 0;   // 暂存待组合的数字
        int section = 0; // 当前节累计值
        boolean inCn = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int d = cnDigit(c);
            if (d >= 0 && d < 10) {
                digit = d;
                inCn = true;
            } else if (c == '十' || c == '百' || c == '千') {
                int unit = c == '十' ? 10 : c == '百' ? 100 : 1000;
                section += (digit == 0 ? 1 : digit) * unit;
                digit = 0;
                inCn = true;
            } else if (c == '两') {
                digit = 2;
                inCn = true;
            } else {
                // 非中文数字字符：先把中文数结算输出
                if (inCn) {
                    out.append(section + digit);
                    section = 0;
                    digit = 0;
                    inCn = false;
                }
                out.append(c);
            }
        }
        if (inCn) {
            out.append(section + digit);
        }
        return out.toString();
    }

    private static int cnDigit(char c) {
        for (int i = 0; i < CN_DIGITS.length; i++) {
            if (c == CN_DIGITS[i].charAt(0)) {
                return i;
            }
        }
        return c == '十' ? 10 : c == '百' ? 100 : c == '千' ? 1000 : -1;
    }

    /** 计算表达式，失败抛 IllegalArgumentException。 */
    public static double eval(String expr) {
        String s = expr.toLowerCase(Locale.ROOT).replace("×", "*").replace("÷", "/")
                .replace("（", "(").replace("）", ")").replace("＋", "+")
                .replace("－", "-").replaceAll("\\s+", "")
                // 1728x6 / 2X(3+4) 这类手写乘号：只转夹在数字/括号之间的 x。
                .replaceAll("(?<=[0-9.)])[xX](?=[0-9(])", "*");
        s = normalizeChinese(s);
        if (s.isEmpty()) {
            throw new IllegalArgumentException("空表达式");
        }
        Calculator c = new Calculator(s);
        double v = c.parseExpr();
        if (c.pos != s.length()) {
            throw new IllegalArgumentException("无法解析: " + s.substring(c.pos));
        }
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            throw new IllegalArgumentException("结果无效");
        }
        return v;
    }

    /** 格式化结果：整数不带小数点，小数最多 6 位。 */
    public static String format(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            return Long.toString((long) v);
        }
        String s = String.format(Locale.ROOT, "%.6f", v);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    // expr = term (('+'|'-') term)*
    private double parseExpr() {
        double v = parseTerm();
        while (pos < src.length()) {
            char op = src.charAt(pos);
            if (op == '+' || op == '-') {
                pos++;
                double r = parseTerm();
                v = (op == '+') ? v + r : v - r;
            } else {
                break;
            }
        }
        return v;
    }

    // term = power (('*'|'/'|'%') power)*
    private double parseTerm() {
        double v = parsePower();
        while (pos < src.length()) {
            char op = src.charAt(pos);
            if (op == '*' || op == '/' || op == '%') {
                pos++;
                double r = parsePower();
                if ((op == '/' || op == '%') && r == 0) {
                    throw new IllegalArgumentException("除数不能为 0");
                }
                v = switch (op) {
                    case '*' -> v * r;
                    case '/' -> v / r;
                    default -> v % r;
                };
            } else {
                break;
            }
        }
        return v;
    }

    // power = factor ('^' power)?   —— 右结合，优先级高于乘除
    private double parsePower() {
        double base = parseFactor();
        if (pos < src.length() && src.charAt(pos) == '^') {
            pos++;
            double exp = parsePower();
            return Math.pow(base, exp);
        }
        return base;
    }

    // factor = ('-'|'+')* primary
    private double parseFactor() {
        int sign = 1;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '-') {
                sign = -sign;
                pos++;
            } else if (c == '+') {
                pos++;
            } else {
                break;
            }
        }
        return sign * parsePrimary();
    }

    // primary = number | '(' expr ')' | function
    private double parsePrimary() {
        if (pos >= src.length()) {
            throw new IllegalArgumentException("表达式不完整");
        }
        char c = src.charAt(pos);
        if (c == '(') {
            pos++;
            double v = parseExpr();
            if (pos >= src.length() || src.charAt(pos) != ')') {
                throw new IllegalArgumentException("缺少右括号");
            }
            pos++;
            return v;
        }
        // 简单函数：sqrt(x), abs(x)
        if (Character.isLetter(c)) {
            int start = pos;
            while (pos < src.length() && Character.isLetter(src.charAt(pos))) {
                pos++;
            }
            String fn = src.substring(start, pos);
            if (pos >= src.length() || src.charAt(pos) != '(') {
                throw new IllegalArgumentException("未知函数: " + fn);
            }
            pos++;
            double arg = parseExpr();
            if (pos >= src.length() || src.charAt(pos) != ')') {
                throw new IllegalArgumentException("函数缺少右括号");
            }
            pos++;
            return switch (fn) {
                case "sqrt" -> Math.sqrt(arg);
                case "abs" -> Math.abs(arg);
                case "floor" -> Math.floor(arg);
                case "ceil" -> Math.ceil(arg);
                case "round" -> Math.round(arg);
                default -> throw new IllegalArgumentException("未知函数: " + fn);
            };
        }
        // 数字
        int start = pos;
        boolean dot = false;
        while (pos < src.length()) {
            char d = src.charAt(pos);
            if (Character.isDigit(d)) {
                pos++;
            } else if (d == '.' && !dot) {
                dot = true;
                pos++;
            } else {
                break;
            }
        }
        if (start == pos) {
            throw new IllegalArgumentException("无效字符: " + c);
        }
        return Double.parseDouble(src.substring(start, pos));
    }

    private Calculator() {
        this("");
    }
}
