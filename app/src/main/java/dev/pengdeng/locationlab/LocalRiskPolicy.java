package dev.pengdeng.locationlab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Offline evidence only. Input identities must be import-local digests, never exported. */
public final class LocalRiskPolicy {
    public static final long DEFAULT_WINDOW_MS = 24L * 60 * 60 * 1000;
    public static final int MAX_OBSERVATIONS = 10000;
    private LocalRiskPolicy() {}

    public static final class Observation {
        final long at;
        final String tenant, user, device;
        public Observation(long at, String tenant, String user, String device) {
            if (at <= 0 || !valid(tenant) || !valid(user) || !valid(device))
                throw new IllegalArgumentException("INVALID_OBSERVATION");
            this.at = at; this.tenant = tenant; this.user = user; this.device = device;
        }
    }
    public static final class ServerRisk {
        public final long at;
        public final int result, reason;
        public ServerRisk(long at, int result, int reason) {
            if (at <= 0 || result < 0 || result > 5 || reason < 0 || reason > 5)
                throw new IllegalArgumentException("INVALID_RISK_ENUM");
            this.at = at; this.result = result; this.reason = reason;
        }
    }
    public static final class Finding {
        public final String kind, label;
        public final int distinct;
        public final long at;
        Finding(String kind, String label, int distinct, long at) {
            this.kind = kind; this.label = label; this.distinct = distinct; this.at = at;
        }
    }
    public static final class Report {
        public final List<Finding> findings;
        public final List<ServerRisk> risks;
        public final int observations;
        Report(List<Finding> findings, List<ServerRisk> risks, int observations) {
            this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
            this.risks = Collections.unmodifiableList(new ArrayList<>(risks));
            this.observations = observations;
        }
        public String summary() {
            int confirmed = 0;
            for (ServerRisk r : risks) if (r.result != 0) confirmed++;
            return "服务端风险回包：" + confirmed + " 条\n本地关联线索：" + findings.size()
                    + " 组\n可关联身份和设备的提交/成功记录：" + observations + " 条\n"
                    + "仅反映已导入日志；未发现线索不代表无风险。";
        }
    }
    private static boolean valid(String value) {
        return value != null && !value.isEmpty() && value.length() <= 256;
    }
    private static final class Window {
        final int ordinal;
        final ArrayDeque<Observation> queue = new ArrayDeque<>();
        final Map<String, Integer> counts = new HashMap<>();
        Window(int ordinal) { this.ordinal=ordinal; }
        void add(Observation o, boolean byDevice, long duration) {
            while (!queue.isEmpty() && o.at - queue.peekFirst().at > duration) {
                Observation old = queue.removeFirst();
                String key = byDevice ? old.user : old.device;
                int left = counts.get(key) - 1;
                if (left == 0) counts.remove(key); else counts.put(key, left);
            }
            queue.addLast(o);
            String key = byDevice ? o.user : o.device;
            counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1);
        }
    }
    public static Report analyze(List<Observation> input, List<ServerRisk> risks, long duration) {
        if (input == null || risks == null || input.size() > MAX_OBSERVATIONS
                || risks.size() > MAX_OBSERVATIONS || duration <= 0 || duration > 7 * DEFAULT_WINDOW_MS)
            throw new IllegalArgumentException("INVALID_ANALYSIS_LIMIT");
        List<Observation> sorted = new ArrayList<>(input);
        if (sorted.contains(null) || risks.contains(null)) throw new IllegalArgumentException("NULL_RECORD");
        sorted.sort(Comparator.comparingLong(o -> o.at));
        Map<String, Window> devices = new LinkedHashMap<>(), users = new LinkedHashMap<>();
        Map<String, Finding> found = new LinkedHashMap<>();
        for (Observation o : sorted) {
            // Digests are separately namespaced; tenant boundaries must never be merged.
            String device = scoped(o.tenant, o.device), user = scoped(o.tenant, o.user);
            Window dw = devices.get(device);
            if (dw == null) { dw = new Window(devices.size()+1); devices.put(device, dw); }
            dw.add(o, true, duration);
            if (dw.counts.size() >= 2) update(found, "D:" + device, "SHARED_DEVICE",
                    "设备 D" + dw.ordinal, dw.counts.size(), o.at);
            Window uw = users.get(user);
            if (uw == null) { uw = new Window(users.size()+1); users.put(user, uw); }
            uw.add(o, false, duration);
            if (uw.counts.size() >= 2) update(found, "U:" + user, "MULTIPLE_DEVICES",
                    "账号 U" + uw.ordinal, uw.counts.size(), o.at);
        }
        List<ServerRisk> ordered = new ArrayList<>(risks);
        ordered.sort(Comparator.comparingLong(r -> r.at));
        return new Report(new ArrayList<>(found.values()), ordered, sorted.size());
    }
    private static String scoped(String tenant, String value) { return tenant.length() + ":" + tenant + value; }
    private static void update(Map<String, Finding> found, String key, String kind, String label,
                               int count, long at) {
        Finding old = found.get(key);
        if (old == null || count > old.distinct) found.put(key, new Finding(kind, label, count, at));
    }
    public static String resultName(int value) {
        switch (value) {
            case 0: return "通过";
            case 1: return "拦截";
            case 2: return "需要人脸处理";
            case 3: return "已做人脸后的风险处理";
            case 4: return "PC 风险无需人脸";
            case 5: return "需要换绑设备处理";
            default: return "未知结果";
        }
    }
    public static String reasonName(int value) {
        switch (value) {
            case 1: return "定位软件相关风险";
            case 2: return "模拟器相关风险";
            case 3: return "设备已被他人绑定";
            case 4: return "多账号使用同一设备打卡";
            case 5: return "模拟 Wi-Fi 相关风险";
            default: return "未提供原因";
        }
    }
}
