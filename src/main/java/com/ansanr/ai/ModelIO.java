package com.ansanr.ai;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 模型/索引资源文件的紧凑读写工具。 */
public final class ModelIO {

    public static void str(DataOutputStream out, String s) throws IOException {
        byte[] b = s == null ? new byte[0] : s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    public static String str(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 1 << 20) {
            throw new IOException("bad string length " + n);
        }
        byte[] b = new byte[n];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    public static void strSet(DataOutputStream out, Set<String> set) throws IOException {
        out.writeInt(set.size());
        for (String s : set) {
            str(out, s);
        }
    }

    public static Set<String> strSet(DataInputStream in) throws IOException {
        int n = in.readInt();
        Set<String> out = new HashSet<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.add(str(in));
        }
        return out;
    }

    public static void strList(DataOutputStream out, List<String> list) throws IOException {
        out.writeInt(list.size());
        for (String s : list) {
            str(out, s);
        }
    }

    public static List<String> strList(DataInputStream in) throws IOException {
        int n = in.readInt();
        List<String> out = new ArrayList<>(Math.max(16, n));
        for (int i = 0; i < n; i++) {
            out.add(str(in));
        }
        return out;
    }

    public static void intSet(DataOutputStream out, Set<Integer> set) throws IOException {
        out.writeInt(set.size());
        for (int v : set) {
            out.writeInt(v);
        }
    }

    public static Set<Integer> intSet(DataInputStream in) throws IOException {
        int n = in.readInt();
        Set<Integer> out = new HashSet<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.add(in.readInt());
        }
        return out;
    }

    public static void strMap(DataOutputStream out, Map<String, String> map) throws IOException {
        out.writeInt(map.size());
        for (Map.Entry<String, String> e : map.entrySet()) {
            str(out, e.getKey());
            str(out, e.getValue());
        }
    }

    public static Map<String, String> strMap(DataInputStream in) throws IOException {
        int n = in.readInt();
        Map<String, String> out = new HashMap<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.put(str(in), str(in));
        }
        return out;
    }

    public static void doubleMap(DataOutputStream out, Map<String, Double> map) throws IOException {
        out.writeInt(map.size());
        for (Map.Entry<String, Double> e : map.entrySet()) {
            str(out, e.getKey());
            out.writeDouble(e.getValue());
        }
    }

    public static Map<String, Double> doubleMap(DataInputStream in) throws IOException {
        int n = in.readInt();
        Map<String, Double> out = new HashMap<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.put(str(in), in.readDouble());
        }
        return out;
    }

    public static void strIntMap(DataOutputStream out, Map<String, Integer> map) throws IOException {
        out.writeInt(map.size());
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            str(out, e.getKey());
            out.writeInt(e.getValue());
        }
    }

    public static Map<String, Integer> strIntMap(DataInputStream in) throws IOException {
        int n = in.readInt();
        Map<String, Integer> out = new HashMap<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.put(str(in), in.readInt());
        }
        return out;
    }

    public static void strSetMap(DataOutputStream out, Map<String, Set<String>> map) throws IOException {
        out.writeInt(map.size());
        for (Map.Entry<String, Set<String>> e : map.entrySet()) {
            str(out, e.getKey());
            strSet(out, e.getValue());
        }
    }

    public static Map<String, Set<String>> strSetMap(DataInputStream in) throws IOException {
        int n = in.readInt();
        Map<String, Set<String>> out = new HashMap<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.put(str(in), strSet(in));
        }
        return out;
    }

    public static void strIntSetMap(DataOutputStream out, Map<String, Set<Integer>> map) throws IOException {
        out.writeInt(map.size());
        for (Map.Entry<String, Set<Integer>> e : map.entrySet()) {
            str(out, e.getKey());
            intSet(out, e.getValue());
        }
    }

    public static Map<String, Set<Integer>> strIntSetMap(DataInputStream in) throws IOException {
        int n = in.readInt();
        Map<String, Set<Integer>> out = new HashMap<>(Math.max(16, n * 2));
        for (int i = 0; i < n; i++) {
            out.put(str(in), intSet(in));
        }
        return out;
    }

    public static InputStream open(String name) {
        return ModelIO.class.getResourceAsStream("/" + name);
    }

    private ModelIO() {
    }
}
