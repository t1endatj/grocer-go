package com.example.grocergo.data;

import com.example.grocergo.R;

/** Reference stall photographs. Merchant cover uploads always take precedence. */
public final class ReferenceShops {
  private ReferenceShops() {}

  public static final class Entry {
    public final String id, asset, source, credit;
    public final int image;

    Entry(String id, int image, String asset, String source, String credit) {
      this.id = id;
      this.image = image;
      this.asset = asset;
      this.source = source;
      this.credit = credit;
    }
  }

  private static final Entry[] ENTRIES = {
    new Entry(
        "S01",
        R.drawable.catalog_shop_s01,
        "catalog_shop_s01.jpg",
        "https://commons.wikimedia.org/wiki/File%3ASaigon_market_vegetables.JPG",
        "Takeaway · CC BY-SA 3.0"),
    new Entry(
        "S02",
        R.drawable.catalog_shop_s02,
        "catalog_shop_s02.jpg",
        "https://commons.wikimedia.org/wiki/File%3AFish_and_produce_in_street_market_-_Hanoi%2C_Vietnam_-_DSC03465.JPG",
        "Daderot · CC0"),
    new Entry(
        "S03",
        R.drawable.catalog_shop_s03,
        "catalog_shop_s03.jpg",
        "https://commons.wikimedia.org/wiki/File%3AHygiene_and_Sanitation_at_Dong_Ha_Poultry_Market_%286877326270%29.jpg",
        "USAID Vietnam · Public domain"),
    new Entry(
        "S04",
        R.drawable.catalog_shop_s04,
        "catalog_shop_s04.jpg",
        "https://commons.wikimedia.org/wiki/File%3ASaigon_Rice_shop.jpg",
        "Takeaway · CC BY-SA 3.0"),
    new Entry(
        "S05",
        R.drawable.catalog_shop_s05,
        "catalog_shop_s05.jpg",
        "https://commons.wikimedia.org/wiki/File%3AA_vegetable_stall_of_Trung_K%C3%ADnh_H%E1%BA%A1_Village_10-12-2025.jpg",
        "Ni.Nguyen.VCLCA · CC BY-SA 4.0"),
    new Entry(
        "S06",
        R.drawable.catalog_shop_s06,
        "catalog_shop_s06.jpg",
        "https://commons.wikimedia.org/wiki/File%3AMau_A_-_meat_vendor_-_P1380897.JPG",
        "User:Vmenkov · CC BY 4.0"),
    new Entry(
        "S07",
        R.drawable.catalog_shop_s07,
        "catalog_shop_s07.jpg",
        "https://commons.wikimedia.org/wiki/File%3AFish_for_sale_in_Phu_Quoc_night_market_Vietnam.jpg",
        "FrogsLegs71 · CC BY-SA 3.0"),
    new Entry(
        "S08",
        R.drawable.catalog_shop_s08,
        "catalog_shop_s08.jpg",
        "https://commons.wikimedia.org/wiki/File%3AKomekobo.JPG",
        "Kaawassey · CC BY-SA 3.0")
  };

  public static Entry find(String id) {
    for (Entry item : ENTRIES) if (item.id.equals(id)) return item;
    return null;
  }
}
