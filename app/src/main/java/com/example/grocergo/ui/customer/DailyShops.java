package com.example.grocergo.ui.customer;

import static com.example.grocergo.ui.common.MarketViews.*;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.grocergo.R;
import com.example.grocergo.data.DeliveryWindows;
import com.example.grocergo.data.DemoStore.ShopStock;
import com.example.grocergo.model.MarketData.Product;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

// đổi món gợi ý theo ngày dựa trên những món sạp đang bán
final class DailyShops {
  private DailyShops() {}

  static void bind(
      MarketViews ui, LinearLayout cards, List<ShopStock> shops, IntConsumer openProduct) {
    int day =
        (int) TimeUnit.MILLISECONDS.toDays(DeliveryWindows.day(System.currentTimeMillis(), 0));
    for (ShopStock shop : shops) {
      Product featured = shop.products.get(Math.floorMod(day, shop.products.size()));
      View tile = ui.inflate(R.layout.view_product, cards);
      ImageView cover = get(tile, R.id.photo);
      ui.productThumbnail(cover, shop.image);
      cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
      OrderPhotos.bindThumbnail(cover, shop.photo);
      text(tile, R.id.label, shop.name);
      text(
          tile,
          R.id.note,
          shop.products.size() + " món đang bán" + (shop.reference ? " · Ảnh tham khảo" : ""));
      visible(get(tile, R.id.amount), false);
      visible(get(tile, R.id.add), false);
      LinearLayout.LayoutParams slot =
          new LinearLayout.LayoutParams(ui.dp(156), ViewGroup.LayoutParams.WRAP_CONTENT);
      if (cards.getChildCount() > 0) slot.setMarginStart(ui.dp(12));
      cards.addView(tile, slot);
      tile.setOnClickListener(v -> show(ui, shop, featured, openProduct));
    }
  }

  private static void show(
      MarketViews ui, ShopStock shop, Product featured, IntConsumer openProduct) {
    View panel = ui.inflate(R.layout.view_shop_stock, null);
    text(panel, R.id.label, shop.name);
    Dialog dialog = ui.showBottomSheet(panel, shop.name);
    get(panel, R.id.close).setOnClickListener(v -> dialog.dismiss());
    LinearLayout items = get(panel, R.id.items);
    IntConsumer select =
        id -> {
          dialog.dismiss();
          openProduct.accept(id);
        };
    ImageView cover = new ImageView(items.getContext());
    cover.setLayoutParams(
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(160)));
    cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
    ui.productThumbnail(cover, shop.image);
    OrderPhotos.bindThumbnail(cover, shop.photo);
    items.addView(cover);
    if (shop.reference) {
      ui.note(items, "Ảnh sạp tham khảo · " + shop.credit);
      ui.sourceLink(items, "Nguồn ảnh và giấy phép", shop.source);
    }
    ui.heading(items, "Gợi ý hôm nay", "", null);
    addProduct(ui, items, featured, select);
    if (shop.products.size() == 1) return;
    ui.heading(items, "Món khác đang bán", "", null);
    for (Product product : shop.products) {
      if (product != featured) addProduct(ui, items, product, select);
    }
  }

  private static void addProduct(
      MarketViews ui, LinearLayout items, Product product, IntConsumer select) {
    View row = ui.inflate(R.layout.view_food, items);
    ImageView photo = get(row, R.id.photo);
    ui.productThumbnail(photo, product.image);
    OrderPhotos.bindThumbnail(photo, product.photo);
    photo.setBackgroundResource(R.drawable.bg_product_photo);
    photo.setClipToOutline(true);
    photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    text(row, R.id.label, product.name);
    text(row, R.id.amount, "›");
    visible(get(row, R.id.note), false);
    row.setBackgroundResource(R.drawable.bg_product_card);
    row.setPadding(ui.dp(8), ui.dp(4), ui.dp(12), ui.dp(4));
    row.setOnClickListener(v -> select.accept(product.id));
    ui.append(items, row, 6);
  }
}
