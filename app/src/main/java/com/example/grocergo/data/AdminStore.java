package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.util.Formatters.searchKey;

import android.content.SharedPreferences;
import android.util.Log;
import com.example.grocergo.model.MarketData.FeePolicy;
import com.example.grocergo.model.MarketData.GeoPoint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// lưu hồ sơ đối tác, khu vực giao và cấu hình quản trị mẫu trên thiết bị
public final class AdminStore {
  public static final String SAMPLE_PHONE = "0900000001";
  private static final String KEY = "grocergo_mobile_admin_v1";

  public enum PartnerStatus {
    PENDING("Chờ duyệt"),
    APPROVED("Đã duyệt"),
    REJECTED("Từ chối");
    public final String label;

    PartnerStatus(String label) {
      this.label = label;
    }
  }

  public static final class Partner {
    public final String id, name, detail;
    public final boolean driver;
    public PartnerStatus status;
    String[] profile;

    Partner(String id, String name, String detail, boolean driver, PartnerStatus status) {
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
    public final GeoPoint center;

    public Area(
        String name,
        int freshRadius,
        int dryRadius,
        String cutoff,
        String start,
        String end,
        boolean active,
        GeoPoint center) {
      this.name = name;
      this.freshRadius = freshRadius;
      this.dryRadius = dryRadius;
      this.cutoff = cutoff;
      this.start = start;
      this.end = end;
      this.active = active;
      this.center = center;
    }
  }

  public static final class Alert {
    public final String id, title, shop, detail;
    public final int variance;
    public boolean reviewed;
    public long createdAt, reviewedAt;
    public String reviewNote = "", evidence = "";
    public List<String> photos = new ArrayList<>();

    Alert(String id, String title, String shop, String detail, int variance) {
      this.id = id;
      this.title = title;
      this.shop = shop;
      this.detail = detail;
      this.variance = variance;
    }
  }

  private static final int SAMPLE_PARTNER_COUNT = 12;
  public final List<Partner> partners =
      new ArrayList<>(
          Arrays.asList(
              new Partner(
                  "S01",
                  "Sạp Rau Cô Lan",
                  "Chợ Thảo Điền · Rau quả",
                  false,
                  PartnerStatus.APPROVED),
              new Partner(
                  "S02", "Sạp Cá Anh Tư", "Chợ Thảo Điền · Cá tươi", false, PartnerStatus.APPROVED),
              new Partner(
                  "S03",
                  "Sạp Gà Bà Năm",
                  "Chợ Thảo Điền · Thịt tươi",
                  false,
                  PartnerStatus.APPROVED),
              new Partner(
                  "S04", "Tiệm Gạo Hương Đồng", "An Khánh · Đồ khô", false, PartnerStatus.APPROVED),
              new Partner(
                  "S05", "Sạp Rau Cô Mai", "Chợ Thảo Điền · Rau quả", false, PartnerStatus.PENDING),
              new Partner(
                  "T01", "Nguyễn Minh An", "Xe máy · 59-AB 248.60", true, PartnerStatus.APPROVED),
              new Partner(
                  "T02", "Lê Hoàng Nam", "Xe máy · 59-B2 193.25", true, PartnerStatus.APPROVED),
              new Partner(
                  "T03", "Trần Quốc Việt", "Xe máy · 59-C1 476.18", true, PartnerStatus.PENDING),
              new Partner(
                  "S06", "Sạp Gà Cô Hạnh", "Vị trí mẫu · Thảo Điền", false, PartnerStatus.APPROVED),
              new Partner(
                  "S07", "Sạp Cá Chú Sáu", "Vị trí mẫu · An Khánh", false, PartnerStatus.APPROVED),
              new Partner(
                  "S08",
                  "Tiệm Gạo Chợ Mới",
                  "Vị trí mẫu · An Khánh",
                  false,
                  PartnerStatus.APPROVED),
              new Partner(
                  "S09",
                  "Bách Hóa Xanh Thảo Điền",
                  "Thảo Điền · Siêu thị đồ khô",
                  false,
                  PartnerStatus.APPROVED)));
  public final List<Area> areas =
      new ArrayList<>(
          Arrays.asList(
              new Area("Thảo Điền", 4, 8, "07:30", "08:30", "10:00", true, THAO_DIEN),
              new Area("An Khánh", 5, 8, "08:30", "10:30", "12:00", true, AN_KHANH),
              new Area("Bình An", 3, 6, "07:30", "08:30", "10:00", false, BINH_AN)));
  public final List<Alert> alerts = new ArrayList<>();
  public FeePolicy fees = FeePolicy.DEFAULT;
  public int maxGapTenths = 20, rotationPercent = 10, normalThreshold = 15, highThreshold = 25;
  public boolean highVariance;
  private final SharedPreferences preferences;

  AdminStore(SharedPreferences preferences) {
    this.preferences = preferences;
    restore();
  }

  String[] demoNames() {
    String[] names = new String[SAMPLE_PARTNER_COUNT + 2];
    names[0] = "Khách hàng · 0900000000";
    names[1] = "Admin · " + SAMPLE_PHONE;
    for (int i = 0; i < SAMPLE_PARTNER_COUNT; i++)
      names[i + 2] = partners.get(i).name + " · " + demoPhone(i + 2);
    return names;
  }

  static String demoPhone(int index) {
    return String.format(java.util.Locale.ROOT, "09000000%02d", index);
  }

  Partner partnerForPhone(String phone) {
    for (int i = 0; i < partners.size(); i++) {
      Partner partner = partners.get(i);
      if (phone.equals(partner.id) || (i < SAMPLE_PARTNER_COUNT && phone.equals(demoPhone(i + 2))))
        return partner;
    }
    return null;
  }

  public String contactPhone(String id) {
    for (int i = 0; i < partners.size(); i++)
      if (partners.get(i).id.equals(id)) {
        return i < SAMPLE_PARTNER_COUNT ? demoPhone(i + 2) : id.matches("0[0-9]{9}") ? id : "";
      }
    return "";
  }

  public Partner partner(String id) {
    for (Partner partner : partners) if (partner.id.equals(id)) return partner;
    return null;
  }

  // ghi hồ sơ đăng ký mới vào danh sách chờ quản trị viên duyệt
  void registerPartner(String phone, String name, String detail, boolean driver) {
    if (partnerForPhone(phone) != null) return;
    partners.add(new Partner(phone, name, detail, driver, PartnerStatus.PENDING));
    save();
  }

  public List<Partner> approvedDrivers() {
    List<Partner> result = new ArrayList<>();
    for (Partner partner : partners)
      if (partner.driver && partner.status == PartnerStatus.APPROVED) result.add(partner);
    return result;
  }

  public void save() {
    try {
      JSONObject state = new JSONObject();
      state.put("fees", writeFees(fees)).put("gap", maxGapTenths).put("rotation", rotationPercent);
      state
          .put("normal", normalThreshold)
          .put("high", highThreshold)
          .put("highVariance", highVariance);
      JSONObject partnerStates = new JSONObject(),
          alertStates = new JSONObject(),
          profiles = new JSONObject();
      JSONArray registered = new JSONArray();
      for (int i = 0; i < partners.size(); i++) {
        Partner partner = partners.get(i);
        partnerStates.put(partner.id, partner.status.ordinal());
        if (partner.profile != null)
          profiles.put(partner.id, new JSONArray(Arrays.asList(partner.profile)));
        if (i >= SAMPLE_PARTNER_COUNT)
          registered.put(
              new JSONObject()
                  .put("id", partner.id)
                  .put("name", partner.name)
                  .put("detail", partner.detail)
                  .put("driver", partner.driver));
      }
      JSONArray records = new JSONArray();
      for (Alert alert : alerts)
        records.put(
            new JSONObject()
                .put("id", alert.id)
                .put("title", alert.title)
                .put("shop", alert.shop)
                .put("detail", alert.detail)
                .put("variance", alert.variance));
      state.put("alertRecords", records);
      JSONObject alertDetails = new JSONObject();
      for (Alert alert : alerts) {
        alertStates.put(alert.id, alert.reviewed);
        alertDetails.put(
            alert.id,
            new JSONObject()
                .put("createdAt", alert.createdAt)
                .put("reviewedAt", alert.reviewedAt)
                .put("note", alert.reviewNote)
                .put("evidence", alert.evidence)
                .put("photos", new JSONArray(alert.photos)));
      }
      state.put("alertDetails", alertDetails);
      JSONArray areaList = new JSONArray();
      for (Area area : areas) {
        JSONObject entry =
            new JSONObject()
                .put("name", area.name)
                .put("fresh", area.freshRadius)
                .put("dry", area.dryRadius)
                .put("cutoff", area.cutoff)
                .put("start", area.start)
                .put("end", area.end)
                .put("active", area.active);
        if (area.center != null) entry.put("lat", area.center.lat).put("lon", area.center.lon);
        areaList.put(entry);
      }
      state
          .put("partners", partnerStates)
          .put("registered", registered)
          .put("profiles", profiles)
          .put("alerts", alertStates)
          .put("areas", areaList);
      if (RemoteActions.enabled()) {
        RemoteActions.admin(state);
        return;
      }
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
      JSONObject partnerStates = state.optJSONObject("partners"),
          alertStates = state.optJSONObject("alerts");
      JSONArray registered = state.optJSONArray("registered");
      if (registered != null)
        for (int i = 0; i < registered.length(); i++) {
          JSONObject partner = registered.getJSONObject(i);
          partners.add(
              new Partner(
                  partner.getString("id"),
                  partner.getString("name"),
                  partner.getString("detail"),
                  partner.optBoolean("driver"),
                  PartnerStatus.PENDING));
        }
      JSONObject profiles = state.optJSONObject("profiles");
      for (Partner partner : partners) {
        if (partnerStates != null) {
          int value = partnerStates.optInt(partner.id, partner.status.ordinal());
          if (value >= 0 && value < PartnerStatus.values().length)
            partner.status = PartnerStatus.values()[value];
        }
        JSONArray profile = profiles == null ? null : profiles.optJSONArray(partner.id);
        int fieldCount = profile == null ? 0 : profile.length();
        if (partner.driver
            ? fieldCount != 3 && fieldCount != 4
            : fieldCount != 2 && fieldCount != 9) continue;
        partner.profile = new String[fieldCount];
        for (int i = 0; i < fieldCount; i++) partner.profile[i] = profile.getString(i);
      }
      // Old fixed demo alerts are intentionally not restored as operational evidence.
      JSONArray records = state.optJSONArray("alertRecords");
      if (records != null)
        for (int i = 0; i < Math.min(200, records.length()); i++) {
          JSONObject entry = records.getJSONObject(i);
          alerts.add(
              new Alert(
                  entry.getString("id"),
                  entry.getString("title"),
                  entry.getString("shop"),
                  entry.getString("detail"),
                  entry.getInt("variance")));
        }
      for (Alert alert : alerts) {
        if (alertStates != null) alert.reviewed = alertStates.optBoolean(alert.id);
        JSONObject all = state.optJSONObject("alertDetails"),
            detail = all == null ? null : all.optJSONObject(alert.id);
        if (detail != null) {
          alert.createdAt = detail.optLong("createdAt");
          alert.reviewedAt = detail.optLong("reviewedAt");
          alert.reviewNote = detail.optString("note");
          alert.evidence = detail.optString("evidence");
          JSONArray photos = detail.optJSONArray("photos");
          if (photos != null)
            for (int i = 0; i < photos.length(); i++) alert.photos.add(photos.getString(i));
        }
      }
      JSONArray areaList = state.optJSONArray("areas");
      if (areaList != null) {
        List<Area> saved = new ArrayList<>();
        for (int i = 0; i < areaList.length(); i++) {
          JSONObject area = areaList.getJSONObject(i);
          saved.add(
              new Area(
                  area.getString("name"),
                  area.getInt("fresh"),
                  area.getInt("dry"),
                  area.getString("cutoff"),
                  area.getString("start"),
                  area.getString("end"),
                  area.optBoolean("active"),
                  areaCenter(area)));
        }
        areas.clear();
        areas.addAll(saved);
      }
    } catch (JSONException error) {
      Log.w("GrocerGo", "Could not restore admin demo data", error);
    }
  }

  private static GeoPoint areaCenter(JSONObject saved) throws JSONException {
    if (saved.has("lat") && saved.has("lon"))
      return new GeoPoint(saved.getDouble("lat"), saved.getDouble("lon"));
    switch (searchKey(saved.getString("name"))) {
      case "thao dien":
        return THAO_DIEN;
      case "an khanh":
        return AN_KHANH;
      case "binh an":
        return BINH_AN;
      default:
        return null;
    }
  }

  static JSONObject writeFees(FeePolicy fees) throws JSONException {
    return new JSONObject()
        .put("base", fees.base)
        .put("included", fees.includedTenths)
        .put("km", fees.perKm)
        .put("stop", fees.perStop)
        .put("commission", fees.commissionPercent);
  }

  static FeePolicy readFees(JSONObject fees) {
    if (fees == null) return FeePolicy.DEFAULT;
    return new FeePolicy(
        fees.optInt("base", 15000),
        fees.optInt("included", 20),
        fees.optInt("km", 4000),
        fees.optInt("stop", 3000),
        Math.max(0, Math.min(100, fees.optInt("commission", 5))));
  }
}
