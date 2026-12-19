package com.example.grocergo.data;

import com.example.grocergo.BuildConfig;
import com.example.grocergo.R;
import com.example.grocergo.model.MarketData.Listing;
import java.util.*;

/**
 * Verified product identity and packshots. Prices below are editable seed prices, not live retail
 * quotes.
 */
public final class ReferenceCatalog {
  private ReferenceCatalog() {}

  public static final String IMAGE_BASE = BuildConfig.API_BASE_URL + "/v1/catalog/images/";

  public static final class Entry {
    public final int id, image, initialPrice;
    public final String oldName, name, brand, packSize, unit, description, source, asset;

    Entry(
        int id,
        int image,
        int price,
        String oldName,
        String name,
        String brand,
        String packSize,
        String unit,
        String description,
        String source,
        String asset) {
      this.id = id;
      this.image = image;
      this.initialPrice = price;
      this.oldName = oldName;
      this.name = name;
      this.brand = brand;
      this.packSize = packSize;
      this.unit = unit;
      this.description = description;
      this.source = source;
      this.asset = asset;
    }

    public String photo() {
      return IMAGE_BASE + asset;
    }

    public boolean matches(Listing item) {
      return id == item.productId
          && name.equals(item.name)
          && brand.equals(item.brand)
          && packSize.equals(item.packSize)
          && unit.equals(item.unit);
    }
  }

  private static final List<Entry> ENTRIES =
      Collections.unmodifiableList(
          Arrays.asList(
              new Entry(
                  6,
                  R.drawable.catalog_product_6,
                  187000,
                  "Gạo thơm",
                  "Gạo thơm ST25 Neptune 5 kg",
                  "Neptune",
                  "5 kg",
                  "gói",
                  "Gạo ST25 đóng túi 5 kg. Kiểm tra thông tin và hạn sử dụng trên bao bì.",
                  "https://cooponline.vn/gao-thom-dac-san-st25-neptune-5kg--s250110752",
                  "catalog_product_6.jpg"),
              new Entry(
                  10007,
                  R.drawable.catalog_product_10007,
                  6500,
                  "Mì gói",
                  "Mì Hảo Hảo tôm chua cay 75 g",
                  "Hảo Hảo",
                  "75 g",
                  "gói",
                  "Mì ăn liền vị tôm chua cay, gói 75 g. Chế biến theo hướng dẫn trên bao bì.",
                  "https://cooponline.vn/mi-hao-hao-vi-tom-chua-cay-goi-75g--s250100224",
                  "catalog_product_10007.jpg"),
              new Entry(
                  10008,
                  R.drawable.catalog_product_10008,
                  42000,
                  "Đậu xanh",
                  "Đậu xanh không vỏ Việt San 500 g",
                  "Việt San",
                  "500 g",
                  "gói",
                  "Đậu xanh đã tách vỏ, gói 500 g; dùng nấu chè, xôi hoặc làm bánh.",
                  "https://thucphamhahien.com/products/dau-xanh-khong-vo-viet-san-500g",
                  "catalog_product_10008.png"),
              new Entry(
                  10009,
                  R.drawable.catalog_product_10009,
                  52000,
                  "Nấm hương khô",
                  "Nấm đông cô khô Việt San 50 g",
                  "Việt San",
                  "50 g",
                  "gói",
                  "Nấm đông cô (nấm hương) khô, gói 50 g. Ngâm và chế biến chín trước khi dùng.",
                  "https://3sach.vn/products/nam-dong-co-kho-viet-san-50gr",
                  "catalog_product_10009.png"),
              new Entry(
                  10010,
                  R.drawable.catalog_product_10010,
                  48000,
                  "Nước mắm",
                  "Nước mắm cá cơm Nam Ngư 900 ml",
                  "Nam Ngư",
                  "900 ml",
                  "chai",
                  "Nước mắm cá cơm Nam Ngư, chai 900 ml. Dùng nêm hoặc pha nước chấm theo khẩu vị.",
                  "https://www.bachhoaxanh.com/nuoc-mam/nuoc-mam-nam-ngu-chai-pet-900ml-15",
                  "catalog_product_10010.jpg"),
              new Entry(
                  10011,
                  R.drawable.catalog_product_10011,
                  12000,
                  "Muối biển",
                  "Muối biển Bạc Liêu Basalco 500 g",
                  "Basalco",
                  "500 g",
                  "gói",
                  "Muối biển Bạc Liêu đóng gói 500 g, dùng làm gia vị hoặc sơ chế thực phẩm.",
                  "https://muoibaclieu.com.vn/san-pham/muoi-hat-500gr/",
                  "catalog_product_10011.jpg"),
              new Entry(
                  10012,
                  R.drawable.catalog_product_10012,
                  26000,
                  "Đường cát trắng",
                  "Đường mía thượng hạng Biên Hòa 1 kg",
                  "Biên Hòa",
                  "1 kg",
                  "gói",
                  "Đường mía Biên Hòa, gói 1 kg. Dùng nấu ăn, pha chế hoặc làm bánh.",
                  "https://cooponline.vn/duong-mia-thuong-hang-bien-hoa-1kg--s250101358",
                  "catalog_product_10012.jpg"),
              new Entry(
                  10013,
                  R.drawable.catalog_product_10013,
                  52000,
                  "Dầu ăn",
                  "Dầu đậu nành Simply 1 lít",
                  "Simply",
                  "1 lít",
                  "chai",
                  "Dầu đậu nành Simply, chai 1 lít. Bảo quản nơi khô mát và đậy kín sau khi sử"
                      + " dụng.",
                  "https://coopsmile.vn/products/dau-dau-nanh-simply-1l",
                  "catalog_product_10013.jpg")));

  public static Entry find(Listing item) {
    for (Entry entry : ENTRIES) if (entry.matches(item)) return entry;
    return null;
  }

  /**
   * Upgrade only untouched built-in dry goods. Never rename merchant entries or rewrite an order
   * snapshot.
   */
  public static void upgradeDefaults(List<Listing> listings) {
    for (Listing item : listings)
      for (Entry entry : ENTRIES) {
        if (item.productId != entry.id
            || !item.name.equals(entry.oldName)
            || !item.brand.isEmpty()
            || !item.packSize.isEmpty()
            || !item.photo.isEmpty()
            || !item.days.isEmpty()) continue;
        if (!item.shop.equals("S04") && !item.shop.equals("S08")) continue;
        item.name = entry.name;
        item.brand = entry.brand;
        item.packSize = entry.packSize;
        item.unit = entry.unit;
        item.price = entry.initialPrice;
        item.photo = entry.photo();
      }
  }
}
