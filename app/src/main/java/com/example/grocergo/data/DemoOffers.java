package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;

import com.example.grocergo.R;
import com.example.grocergo.model.MarketData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// chuẩn bị danh mục mẫu theo từng gian hàng và khu vực giao
final class DemoOffers {
  static final int THAO_DIEN = 1, AN_KHANH = 2, BOTH = THAO_DIEN | AN_KHANH;
  private static final String[] AS_IS = {"Để nguyên"};
  private static final int[] NO_PREP_FEE = {0};
  private static final String FRESH_STORAGE = "Bảo quản trong ngăn mát.";
  private static final String DRY_STORAGE = "Đậy kín, để ở nơi khô ráo.";
  private static final int FIRST_CUT = 7;
  // ảnh của từng phần thịt theo mã mẫu 7–26
  private static final int[] CUT_IMAGES = {
    R.drawable.market_chicken_wings, R.drawable.market_chicken_breast, R.drawable.market_duck_legs,
    R.drawable.market_duck, R.drawable.market_pork, R.drawable.market_pork_ribs,
    R.drawable.market_beef_tenderloin, R.drawable.market_beef_shank,
        R.drawable.market_chicken_head_neck,
    R.drawable.market_chicken_feet, R.drawable.market_whole_chicken, R.drawable.market_duck_wings,
    R.drawable.market_duck_neck_wings, R.drawable.market_half_duck, R.drawable.market_whole_duck,
    R.drawable.market_pork_shoulder, R.drawable.market_pork_leg, R.drawable.market_pork_hock,
    R.drawable.market_beef_flank, R.drawable.market_beef_brisket
  };
  private static final Product FISH_SAUCE =
      sample(
          10010,
          "Nước mắm",
          SEASONING,
          R.drawable.market_fish_sauce,
          48000,
          "chai",
          "Nước mắm vị đậm, dùng nêm hoặc pha nước chấm.");
  private static final List<Product> EXTRA_PRODUCTS =
      Arrays.asList(
          sample(
              10001,
              "Rau muống",
              PRODUCE,
              R.drawable.market_water_spinach,
              16000,
              "mớ",
              "Rau thân giòn, hợp xào tỏi hoặc luộc."),
          sample(
              10002,
              "Cải thìa",
              PRODUCE,
              R.drawable.market_bok_choy,
              38000,
              "kg",
              "Cải ngọt nhẹ, dùng nấu canh hoặc xào."),
          sample(
              10003,
              "Cà rốt",
              PRODUCE,
              R.drawable.market_carrot,
              32000,
              "kg",
              "Củ giòn, vị ngọt, dùng nấu súp hoặc hầm."),
          sample(
              10004,
              "Khoai tây",
              PRODUCE,
              R.drawable.market_potato,
              35000,
              "kg",
              "Khoai ruột vàng, hợp chiên, nghiền hoặc nấu canh."),
          sample(
              10005,
              "Cá thu",
              MEAT,
              R.drawable.market_mackerel,
              175000,
              "kg",
              "Cá thu thịt chắc, hợp kho hoặc áp chảo."),
          sample(
              10006,
              "Tôm sú",
              MEAT,
              R.drawable.market_shrimp,
              235000,
              "kg",
              "Tôm sú vỏ sọc, thịt giòn ngọt, hợp hấp hoặc nướng."),
          sample(
              10007,
              "Mì gói",
              DRY_GOODS,
              R.drawable.market_instant_noodles,
              6500,
              "gói",
              "Mì ăn liền, bán theo gói."),
          sample(
              10008,
              "Đậu xanh",
              DRY_GOODS,
              R.drawable.market_mung_beans,
              42000,
              "gói",
              "Đậu xanh nguyên vỏ, dùng nấu chè hoặc xôi."),
          sample(
              10009,
              "Nấm hương khô",
              DRY_GOODS,
              R.drawable.market_dried_mushrooms,
              52000,
              "gói",
              "Nấm hương sấy khô, ngâm trước khi nấu."),
          FISH_SAUCE,
          sample(
              10011,
              "Muối biển",
              SEASONING,
              R.drawable.market_salt,
              12000,
              "gói",
              "Muối biển hạt, dùng nêm hoặc sơ chế thực phẩm."),
          sample(
              10012,
              "Đường cát trắng",
              SEASONING,
              R.drawable.market_sugar,
              26000,
              "gói",
              "Đường cát dùng pha chế, nấu chè hoặc làm bánh."),
          sample(
              10013,
              "Dầu ăn",
              SEASONING,
              R.drawable.market_cooking_oil,
              52000,
              "chai",
              "Dầu thực vật dùng chiên và xào."));

  private DemoOffers() {}

  static List<Listing> seed() {
    List<Listing> list = new ArrayList<>();
    String[] sellers = {"S01", "S01", "S03", "S02", "S01", "S04"};
    for (Product product : catalog()) {
      String unit = product.byWeight() ? "kg" : product.unit;
      int price = product.byWeight() ? product.price * 1000 / product.grams : product.price;
      list.add(
          new Listing(
              product.id,
              product.id,
              sellers[product.id - 1],
              product.id == 5 ? THAO_DIEN : BOTH,
              product.name,
              price,
              product.department - 1,
              unit,
              true));
    }
    list.add(new Listing(101, 1, "S05", THAO_DIEN, "Dưa leo baby", 40000, 0, "kg", true));
    list.add(new Listing(102, 3, "S06", AN_KHANH, "Đùi gà tươi", 104000, 1, "kg", true));
    list.add(new Listing(103, 4, "S07", BOTH, "Cá chẽm tươi", 142000, 1, "kg", true));
    list.add(new Listing(104, 5, "S05", THAO_DIEN, "Bơ Hass", 82000, 0, "kg", true));
    list.add(new Listing(105, 6, "S08", AN_KHANH, "Gạo thơm", 34000, 2, "gói", true));
    list.add(new Listing(201, 10007, "S09", BOTH, "Mì gói", 6500, 2, "gói", true));
    list.add(new Listing(202, 10010, "S09", BOTH, "Nước mắm", 48000, 3, "chai", true));
    list.add(new Listing(203, 10011, "S09", BOTH, "Muối biển", 12000, 3, "gói", true));
    list.add(new Listing(204, 10012, "S09", BOTH, "Đường cát trắng", 26000, 3, "gói", true));
    list.add(new Listing(205, 10013, "S09", BOTH, "Dầu ăn", 52000, 3, "chai", true));
    addMeat(list, 7, "Cánh gà", 82000, "S03");
    addMeat(list, 8, "Ức gà", 94000, "S03");
    addMeat(list, 9, "Đùi vịt", 98000, "S06");
    addMeat(list, 10, "Ức vịt", 125000, "S06");
    addMeat(list, 11, "Ba rọi heo", 142000, "S03");
    addMeat(list, 12, "Sườn non heo", 160000, "S03");
    addMeat(list, 13, "Thăn bò", 258000, "S06");
    addMeat(list, 14, "Bắp bò", 238000, "S06");
    list.addAll(catalogAdditions());
    return list;
  }

  static List<Listing> catalogAdditions() {
    List<Listing> list = new ArrayList<>();
    addMeat(list, 15, "Đầu cổ gà", 48000, "S03");
    addMeat(list, 16, "Chân gà", 65000, "S03");
    list.add(new Listing(17, 17, "S03", BOTH, "Gà nguyên con", 180000, 1, "con", true));
    addMeat(list, 18, "Cánh vịt", 88000, "S06");
    addMeat(list, 19, "Cổ cánh vịt", 58000, "S06");
    addMeat(list, 20, "Vịt nửa con", 102000, "S06");
    list.add(new Listing(21, 21, "S06", BOTH, "Vịt nguyên con", 165000, 1, "con", true));
    addMeat(list, 22, "Nạc vai heo", 146000, "S03");
    addMeat(list, 23, "Thịt đùi heo", 132000, "S03");
    addMeat(list, 24, "Chân giò heo", 114000, "S03");
    addMeat(list, 25, "Nạm bò", 225000, "S06");
    addMeat(list, 26, "Gầu bò", 248000, "S06");
    for (Product product : EXTRA_PRODUCTS) {
      String seller =
          product.department == PRODUCE ? "S01" : product.department == MEAT ? "S02" : "S04";
      list.add(
          new Listing(
              product.id,
              product.id,
              seller,
              BOTH,
              product.name,
              product.price,
              product.department - 1,
              product.unit,
              true));
    }
    return list;
  }

  private static Product sample(
      int id, String name, int department, int image, int price, String unit, String description) {
    return new Product(
        id,
        name,
        department,
        image,
        price,
        unit.equals("kg") ? 1000 : 1,
        unit,
        "",
        "Việt Nam",
        isDryDepartment(department) ? DRY_STORAGE : FRESH_STORAGE,
        description,
        AS_IS,
        NO_PREP_FEE);
  }

  private static void addMeat(List<Listing> list, int id, String name, int price, String seller) {
    list.add(new Listing(id, id, seller, BOTH, name, price, 1, "kg", true));
  }

  static int area(Address address) {
    if (address.point == null) return address.tenths <= 25 ? THAO_DIEN : AN_KHANH;
    return address.point.distanceTo(MarketData.THAO_DIEN)
            <= address.point.distanceTo(MarketData.AN_KHANH)
        ? THAO_DIEN
        : AN_KHANH;
  }

  static GeoPoint shopPoint(AdminStore.Partner partner) {
    String[] details = partner.detail.split(" · ");
    String[] point = details[details.length - 1].split(", ");
    if (point.length == 2) {
      try {
        double lat = Double.parseDouble(point[0]), lon = Double.parseDouble(point[1]);
        if (Math.abs(lat) <= 90 && Math.abs(lon) <= 180) return new GeoPoint(lat, lon);
      } catch (NumberFormatException ignored) {
        // hồ sơ mẫu có thể chưa lưu tọa độ
      }
    }
    return sampleShopPoint(partner.name);
  }

  static int gramsPerUnit(Listing item) {
    if (item.unit.equals("kg")) return 1000;
    if (item.unit.equals("g")) return 1;
    return 0;
  }

  // tạo dữ liệu món hiển thị từ thông tin sạp và giá đã tính
  static Product snapshot(Listing item, String shop, int price) {
    Product template =
        template(item.sourceId > 0 ? item.sourceId : item.productId, item.department);
    int basis = gramsPerUnit(item);
    if (basis == 0) basis = item.productId == 6 ? 1000 : 1;
    ReferenceCatalog.Entry reference = ReferenceCatalog.find(item);
    boolean knownTemplate = template.id == (item.sourceId > 0 ? item.sourceId : item.productId);
    Product product =
        new Product(
            item.productId,
            item.name,
            item.department + 1,
            reference != null
                ? reference.image
                : knownTemplate ? template.image : R.drawable.ic_shop,
            price,
            basis,
            item.unit,
            shop,
            reference != null || item.department == 0
                ? ""
                : item.productId == template.id ? template.origin : "",
            template.storage,
            reference != null
                ? reference.description
                : item.productId == template.id
                    ? template.description
                    : "Thông tin sản phẩm do gian hàng cung cấp.",
            AS_IS,
            NO_PREP_FEE,
            productDetails(item.productId));
    product.brand = item.brand;
    product.packSize = item.packSize;
    product.photo = item.photo;
    if (reference != null) {
      product.infoSource = reference.source;
      if (item.photo.equals(reference.photo()) || item.photo.isEmpty()) {
        product.photo = reference.photo();
        product.photoSource = reference.source;
        product.photoCredit = "Ảnh bao bì sản phẩm từ trang nguồn";
      }
    }
    product.fishFamily = item.fishFamily;
    product.fishMode = item.fishMode;
    product.fishSize = item.fishSize;
    product.fishGrams = item.fishGrams;
    product.sourceId = item.sourceId;
    return product;
  }

  // bổ sung thông tin mẫu cho món đã có dữ liệu chi tiết
  private static ProductDetails productDetails(int id) {
    switch (id) {
      case 1:
        return new ProductDetails(
            null,
            "3–5 ngày trong ngăn mát",
            "Quanh năm",
            "Chọn quả chắc, vỏ xanh đều. Rửa dưới vòi nước trước khi ăn.",
            "Salad dưa leo, dưa góp");
      case 2:
        return new ProductDetails(
            null,
            "2–4 ngày ở nơi thoáng mát",
            "Quanh năm",
            "Chọn quả căng, còn cuống và không bị dập.",
            "Salad cà chua, sốt cho mì");
      case 5:
        return new ProductDetails(
            null,
            "2–3 ngày trong ngăn mát sau khi chín",
            "",
            "Chọn quả hơi mềm khi ấn nhẹ nếu muốn dùng ngay.",
            "Sinh tố bơ, bánh mì phết bơ");
      default:
        return null;
    }
  }

  static Product template(int id, int department) {
    for (Product product : catalog()) if (product.id == id) return product;
    for (Product product : EXTRA_PRODUCTS) if (product.id == id) return product;
    int cut = id - FIRST_CUT;
    if (cut >= 0 && cut < CUT_IMAGES.length) {
      return sample(
          id, "", MEAT, CUT_IMAGES[cut], 0, "kg", "Thịt tươi, bảo quản lạnh trước khi chế biến.");
    }
    return sample(
        -1,
        "",
        department + 1,
        R.drawable.ic_shop,
        0,
        "gói",
        "Thông tin sản phẩm do gian hàng cung cấp.");
  }
}
