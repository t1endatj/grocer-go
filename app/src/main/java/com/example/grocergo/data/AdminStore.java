package com.example.grocergo.data;

import android.content.SharedPreferences;
import android.util.Log;
import com.example.grocergo.model.MarketData.FeePolicy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class AdminStore {
    public static final String SAMPLE_PHONE = "0900000001";
    private static final String KEY = "grocergo_mobile_admin_v1";

    public enum PartnerStatus {
        PENDING("Chờ duyệt"), APPROVED("Đã duyệt"), REJECTED("Từ chối");
        public final String label;
        PartnerStatus(String label) { this.label = label; }
    }

    public static final class Partner {
        public final String id, name, detail;
        public final boolean driver;
        public PartnerStatus status;
        public Partner(String id, String name, String detail, boolean driver, PartnerStatus status) {
            this.id = id;
            this.name = name;
            this.detail = detail;
            this.driver = driver;
            this.status = status;
        }
    }

    public static final class Area {
        public final String name, cutoff, start, end;
        public final int freshRadius, dryRadius;
        public final boolean active;
        public Area(String name, int freshRadius, int dryRadius, String cutoff, String start, String end, boolean active) {
            this.name = name;
            this.freshRadius = freshRadius;
            this.dryRadius = dryRadius;
            this.cutoff = cutoff;
            this.start = start;
            this.end = end;
            this.active = active;
        }
    }

    public static final class Alert {
        public final String id, title, shop, detail;
        public final int variance;
        public boolean reviewed;
        public Alert(String id, String title, String shop, String detail, int variance) {
            this.id = id;
            this.title = title;
            this.shop = shop;
            this.detail = detail;
            this.variance = variance;
        }
    }

    public final List<Partner> partners = Arrays.asList(
        new Partner("S01", "Sạp Rau Cô Lan", "Chợ Thảo Điền · Rau quả", false, PartnerStatus.APPROVED),
        new Partner("S02", "Sạp Cá Anh Tư", "Chợ Thảo Điền · Cá tươi", false, PartnerStatus.APPROVED),
        new Partner("S03", "Sạp Gà Bà Năm", "Chợ Thảo Điền · Thịt tươi", false, PartnerStatus.APPROVED),
        new Partner("S04", "Tiệm Gạo Hương Đồng", "An Khánh · Đồ khô", false, PartnerStatus.APPROVED),
        new Partner("S05", "Sạp Rau Cô Mai", "Chợ Thảo Điền · Rau quả", false, PartnerStatus.PENDING),
        new Partner("T01", "Nguyễn Minh An", "Xe máy · 59-AB 248.60", true, PartnerStatus.APPROVED),
        new Partner("T02", "Lê Hoàng Nam", "Xe máy · 59-B2 193.25", true, PartnerStatus.APPROVED),
        new Partner("T03", "Trần Quốc Việt", "Xe máy · 59-C1 476.18", true, PartnerStatus.PENDING)
    );
    public final List<Area> areas = new ArrayList<>(Arrays.asList(
        new Area("Thảo Điền", 4, 8, "07:30", "08:30", "09:30", true),
        new Area("An Khánh", 5, 8, "08:30", "10:30", "11:45", true),
        new Area("Bình An", 3, 6, "07:30", "08:30", "09:30", false)
    ));
    public final List<Alert> alerts = Arrays.asList(
        new Alert("CB103", "Giá cá chẽm cao", "Sạp Cá Anh Tư", "Đơn giá cao hơn mức trung bình khu vực 18%.", 18),
        new Alert("CB102", "Trùng ảnh cân", "Sạp Gà Bà Năm", "Dữ liệu mẫu có hai lượt cân trùng ảnh.", -1),
        new Alert("CB101", "Giá cà chua tăng", "Sạp Rau Cô Lan", "Đơn giá cao hơn mức trung bình khu vực 16%.", 16)
    );
    public FeePolicy fees = FeePolicy.DEFAULT;
    public int maxGapTenths = 20, rotationPercent = 10, normalThreshold = 15, highThreshold = 25;
    public boolean highVariance;
    private final SharedPreferences preferences;

    public AdminStore(SharedPreferences preferences) {
        this.preferences = preferences;
        restore();
    }

    public String[] approvedDrivers() {
        List<String> result = new ArrayList<>();
        for (Partner partner : partners)
            if (partner.driver && partner.status == PartnerStatus.APPROVED) result.add(partner.name);
        return result.toArray(new String[0]);
    }

    public void save() {
        try {
            JSONObject state = new JSONObject();
            state.put("fees", writeFees(fees)).put("gap", maxGapTenths).put("rotation", rotationPercent);
            state.put("normal", normalThreshold).put("high", highThreshold).put("highVariance", highVariance);
            JSONObject partnerStates = new JSONObject(), alertStates = new JSONObject();
            for (Partner partner : partners) partnerStates.put(partner.id, partner.status.ordinal());
            for (Alert alert : alerts) alertStates.put(alert.id, alert.reviewed);
            JSONArray areaList = new JSONArray();
            for (Area area : areas) areaList.put(new JSONObject().put("name", area.name).put("fresh", area.freshRadius)
                .put("dry", area.dryRadius).put("cutoff", area.cutoff).put("start", area.start)
                .put("end", area.end).put("active", area.active));
            state.put("partners", partnerStates).put("alerts", alertStates).put("areas", areaList);
            preferences.edit().putString(KEY, state.toString()).apply();
        } catch (JSONException error) {
            Log.w("GrocerGo", "Could not save admin demo data", error);
        }
    }

    private void restore() {
        String content = preferences.getString(KEY, "");
        if (content.isEmpty()) return;
        try {
            JSONObject state = new JSONObject(content);
            fees = readFees(state.optJSONObject("fees"));
            maxGapTenths = state.optInt("gap", 20);
            rotationPercent = state.optInt("rotation", 10);
            normalThreshold = state.optInt("normal", 15);
            highThreshold = state.optInt("high", 25);
            highVariance = state.optBoolean("highVariance");
            JSONObject partnerStates = state.optJSONObject("partners"), alertStates = state.optJSONObject("alerts");
            for (Partner partner : partners) if (partnerStates != null) {
                int value = partnerStates.optInt(partner.id, partner.status.ordinal());
                if (value >= 0 && value < PartnerStatus.values().length)
                    partner.status = PartnerStatus.values()[value];
            }
            for (Alert alert : alerts) if (alertStates != null) alert.reviewed = alertStates.optBoolean(alert.id);
            JSONArray areaList = state.optJSONArray("areas");
            if (areaList != null) {
                List<Area> saved = new ArrayList<>();
                for (int i = 0; i < areaList.length(); i++) {
                    JSONObject area = areaList.getJSONObject(i);
                    saved.add(new Area(area.getString("name"), area.getInt("fresh"), area.getInt("dry"),
                        area.getString("cutoff"), area.getString("start"), area.getString("end"), area.optBoolean("active")));
                }
                areas.clear();
                areas.addAll(saved);
            }
        } catch (JSONException error) {
            Log.w("GrocerGo", "Could not restore admin demo data", error);
        }
    }

    public static JSONObject writeFees(FeePolicy fees) throws JSONException {
        return new JSONObject().put("base", fees.base).put("included", fees.includedTenths)
            .put("km", fees.perKm).put("stop", fees.perStop).put("parking", fees.parking);
    }

    public static FeePolicy readFees(JSONObject fees) {
        if (fees == null) return FeePolicy.DEFAULT;
        return new FeePolicy(fees.optInt("base", 15000), fees.optInt("included", 20), fees.optInt("km", 4000),
            fees.optInt("stop", 3000), fees.optInt("parking", 5000));
    }
}
