package com.example.grocergo.data;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// giữ phiên đăng nhập mẫu và xác định vai trò theo số điện thoại
public final class DemoAccounts {
  public static final String SAMPLE_OTP = "123456";

  public enum Role {
    CUSTOMER("Khách hàng"),
    SELLER("Người bán"),
    DRIVER("Tài xế"),
    ADMIN("Admin");
    public final String label;

    Role(String label) {
      this.label = label;
    }
  }

  private final AdminStore admin;
  private final Runnable persist;
  private final Set<String> customers = new LinkedHashSet<>();
  private final Map<String, String> customerNames = new LinkedHashMap<>();
  private String phone = "";
  private JSONObject customerProfiles = new JSONObject();

  public String[] customerProfile() {
    JSONArray saved = customerProfiles.optJSONArray(phone);
    return new String[] {
      customerName(),
      saved == null ? "" : saved.optString(1),
      saved == null ? "" : saved.optString(2),
      saved == null ? "Chưa cung cấp" : saved.optString(3, "Chưa cung cấp"),
      saved == null ? "" : saved.optString(4)
    };
  }

  public static boolean validEmail(String value) {
    return value.isEmpty() || value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
  }

  public static boolean validProfile(String[] values) {
    if (values.length != 5 || values[0].trim().isEmpty() || values[0].length() > 48) return false;
    if (!validEmail(values[1])) return false;
    if (!values[2].isEmpty())
      try {
        java.text.SimpleDateFormat format =
            new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        format.setLenient(false);
        if (values[2].length() != 10
            || format.parse(values[2]).getTime() > System.currentTimeMillis()) return false;
      } catch (Exception invalid) {
        return false;
      }
    return java.util.Arrays.asList("Chưa cung cấp", "Nữ", "Nam", "Khác").contains(values[3]);
  }

  public boolean saveCustomerProfile(String[] values) {
    if (!validProfile(values)) return false;
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveCustomerProfile", (Object) values);
      return true;
    }
    if (!isSignedIn() || role() != Role.CUSTOMER) return false;
    try {
      customerProfiles.put(phone, new JSONArray(java.util.Arrays.asList(values)));
      customerNames.put(phone, values[0].trim());
      persist.run();
      return true;
    } catch (JSONException e) {
      return false;
    }
  }

  DemoAccounts(AdminStore admin, Runnable persist) {
    this.admin = admin;
    this.persist = persist;
  }

  public String phone() {
    return phone;
  }

  public String customerName() {
    return customerNames.getOrDefault(phone, "");
  }

  public boolean saveCustomerName(String value) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveCustomerName", value);
      return true;
    }
    String name = value.trim();
    if (!isSignedIn() || role() != Role.CUSTOMER || name.isEmpty() || name.length() > 48)
      return false;
    customerNames.put(phone, name);
    persist.run();
    return true;
  }

  public boolean isSignedIn() {
    return !phone.isEmpty();
  }

  public boolean isAdmin() {
    return AdminStore.SAMPLE_PHONE.equals(phone);
  }

  public String[] demoAccounts() {
    return admin.demoNames();
  }

  public String demoPhone(int index) {
    return AdminStore.demoPhone(index);
  }

  public boolean hasAccount(String number) {
    return AdminStore.SAMPLE_PHONE.equals(number)
        || AdminStore.demoPhone(0).equals(number)
        || admin.partnerForPhone(number) != null
        || customers.contains(number);
  }

  public Role role() {
    if (isAdmin()) return Role.ADMIN;
    AdminStore.Partner partner = partner();
    return partner == null ? Role.CUSTOMER : partner.driver ? Role.DRIVER : Role.SELLER;
  }

  public boolean awaitsApproval() {
    AdminStore.Partner partner = partner();
    return partner != null && partner.status != AdminStore.PartnerStatus.APPROVED;
  }

  public boolean approvalRejected() {
    AdminStore.Partner partner = partner();
    return partner != null && partner.status == AdminStore.PartnerStatus.REJECTED;
  }

  public String partnerName() {
    AdminStore.Partner partner = partner();
    return partner == null ? "" : partner.name;
  }

  AdminStore.Partner partner() {
    return admin.partnerForPhone(phone);
  }

  public boolean login(String number, String code) {
    if (!validPhone(number) || !SAMPLE_OTP.equals(code) || !hasAccount(number)) return false;
    startSession(number);
    return true;
  }

  public static boolean validPhone(String number) {
    return number.matches("0[0-9]{9}");
  }

  public String registrationError(String number, Role role) {
    if (role == Role.ADMIN) return "Dùng Đăng nhập cho tài khoản quản trị.";
    if (hasAccount(number)) return "Số này đã có tài khoản. Hãy dùng Đăng nhập.";
    return "";
  }

  // tạo tài khoản khách ngay và đưa hồ sơ đối tác vào hàng chờ duyệt
  public boolean register(String number, String code, Role role, String name, String detail) {
    if (!validPhone(number)
        || !SAMPLE_OTP.equals(code)
        || !registrationError(number, role).isEmpty()) return false;
    if (role == Role.CUSTOMER) customers.add(number);
    else if (role == Role.SELLER || role == Role.DRIVER)
      admin.registerPartner(number, name, detail, role == Role.DRIVER);
    startSession(number);
    return true;
  }

  public void logout() {
    startSession("");
  }

  private void startSession(String number) {
    phone = number;
    persist.run();
  }

  void writeState(JSONObject state) throws JSONException {
    state.put("phone", phone).put("customers", new JSONArray(customers));
    state
        .put("customerNames", new JSONObject(customerNames))
        .put("customerProfiles", customerProfiles);
  }

  void restoreState(JSONObject state) throws JSONException {
    phone = state.optString("phone");
    customerProfiles = state.optJSONObject("customerProfiles");
    if (customerProfiles == null) customerProfiles = new JSONObject();
    JSONArray saved = state.optJSONArray("customers");
    if (saved != null) for (int i = 0; i < saved.length(); i++) customers.add(saved.getString(i));
    JSONObject names = state.optJSONObject("customerNames");
    if (names != null) {
      Iterator<String> keys = names.keys();
      while (keys.hasNext()) {
        String customer = keys.next();
        if (customers.contains(customer)) customerNames.put(customer, names.optString(customer));
      }
    }
  }

  void reset() {
    customers.clear();
    customerNames.clear();
    customerProfiles = new JSONObject();
    phone = "";
  }
}
