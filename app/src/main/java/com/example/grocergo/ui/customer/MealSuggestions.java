package com.example.grocergo.ui.customer;

import static com.example.grocergo.ui.common.MarketViews.get;
import static com.example.grocergo.ui.common.MarketViews.text;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import java.util.LinkedHashSet;
import java.util.Set;

// lưu nguyên liệu trong giao diện giỏ theo tài khoản cho đến khi có lượng mua
public final class MealSuggestions {
  private enum Ingredient {
    TOMATO("Cà chua", R.drawable.market_tomato),
    SPROUTS("Giá đỗ", R.drawable.meal_gia),
    PINEAPPLE("Thơm", R.drawable.meal_thom),
    CILANTRO("Ngò", R.drawable.meal_ngo),
    RICE("Cơm", R.drawable.meal_com),
    FISH("Cá", R.drawable.market_fish),
    FISH_SAUCE("Nước mắm", R.drawable.market_fish_sauce);

    final String label;
    final int image;

    Ingredient(String label, int image) {
      this.label = label;
      this.image = image;
    }
  }

  private enum Meal {
    SOUR_SOUP(
        "Canh chua", R.drawable.meal_canh_chua,
        Ingredient.TOMATO, Ingredient.SPROUTS, Ingredient.PINEAPPLE, Ingredient.CILANTRO),
    TOMATO_FISH(
        "Cơm cá sốt cà chua", R.drawable.meal_com_ca,
        Ingredient.RICE, Ingredient.FISH, Ingredient.TOMATO, Ingredient.FISH_SAUCE);

    final String title;
    final int image;
    final Ingredient[] ingredients;

    Meal(String title, int image, Ingredient... ingredients) {
      this.title = title;
      this.image = image;
      this.ingredients = ingredients;
    }
  }

  private final MainActivity app;
  private final MarketViews ui;
  private final DemoStore data;
  private final SharedPreferences drafts;
  private boolean confirming;

  public MealSuggestions(MainActivity app, MarketViews ui, DemoStore data, SharedPreferences drafts) {
    this.app = app;
    this.ui = ui;
    this.data = data;
    this.drafts = drafts;
  }

  void bindBanner(View banner) {
    LinearLayout options = get(banner, R.id.meal_options);
    for (Meal meal : Meal.values()) {
      View option = ui.inflate(R.layout.view_meal_option, options);
      ui.productThumbnail(get(option, R.id.photo), meal.image);
      text(option, R.id.label, meal.title);
      option.setOnClickListener(v -> showConfirmation(meal));
      LinearLayout.LayoutParams slot = (LinearLayout.LayoutParams) option.getLayoutParams();
      if (options.getChildCount() > 0) slot.setMarginStart(ui.dp(8));
      options.addView(option, slot);
    }
  }

  private void showConfirmation(Meal meal) {
    View panel = ui.inflate(R.layout.view_meal_confirmation, null);
    text(panel, R.id.label, meal.title);
    LinearLayout ingredients = get(panel, R.id.meal_ingredients);
    for (Ingredient ingredient : meal.ingredients) addIngredient(ingredients, ingredient);
    int saved = people(meal);
    int[] servings = {saved > 0 ? saved : 2};
    View less = get(panel, R.id.meal_less);
    View more = get(panel, R.id.meal_more);
    Runnable update = () -> {
      text(panel, R.id.meal_servings, String.valueOf(servings[0]));
      less.setEnabled(servings[0] > 1);
      more.setEnabled(servings[0] < 99);
    };
    less.setOnClickListener(v -> {
      servings[0]--;
      update.run();
    });
    more.setOnClickListener(v -> {
      servings[0]++;
      update.run();
    });
    update.run();

    Dialog dialog = ui.showBottomSheet(panel, meal.title);
    confirming = true;
    dialog.setOnDismissListener(ignored -> confirming = false);
    get(panel, R.id.close).setOnClickListener(v -> dialog.dismiss());
    get(panel, R.id.meal_confirm).setOnClickListener(v -> {
      drafts.edit().putInt(key(meal), servings[0]).apply();
      dialog.dismiss();
      app.cart();
    });
  }

  boolean bindCart(LinearLayout items) {
    Set<Ingredient> ingredients = selectedIngredients();
    if (ingredients.isEmpty()) return false;
    LinearLayout card = ui.card(items);
    ui.title(card, "Nguyên liệu chờ chọn lượng");
    ui.note(card, "Các nguyên liệu này chưa được tính vào tiền hàng.");
    for (Meal meal : Meal.values()) {
      int servings = people(meal);
      if (servings > 0) addMealSummary(card, meal, servings);
    }
    ui.divider(card);
    for (Ingredient ingredient : ingredients) addIngredient(card, ingredient);
    return true;
  }

  private void addMealSummary(LinearLayout card, Meal meal, int servings) {
    LinearLayout row = ui.row(card, 4);
    TextView summary = (TextView) ui.inflate(R.layout.view_body, row);
    summary.setText(meal.title + " · " + servings + " người");
    row.addView(summary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    ImageButton remove = ui.icon(row, R.drawable.ic_close, "Bỏ nguyên liệu cho " + meal.title, () -> {
      drafts.edit().remove(key(meal)).apply();
      app.refresh();
    });
    row.addView(remove, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
  }

  private void addIngredient(LinearLayout parent, Ingredient ingredient) {
    View row = ui.inflate(R.layout.view_meal_ingredient, parent);
    ui.productThumbnail(get(row, R.id.photo), ingredient.image);
    text(row, R.id.label, ingredient.label);
    ui.append(parent, row, 4);
  }

  public int ingredientCount() {
    return selectedIngredients().size();
  }

  public boolean isConfirming() {
    return confirming;
  }

  private Set<Ingredient> selectedIngredients() {
    Set<Ingredient> ingredients = new LinkedHashSet<>();
    for (Meal meal : Meal.values()) {
      if (people(meal) > 0) {
        for (Ingredient ingredient : meal.ingredients) ingredients.add(ingredient);
      }
    }
    return ingredients;
  }

  private int people(Meal meal) {
    return data.accounts().isSignedIn() ? drafts.getInt(key(meal), 0) : 0;
  }

  private String key(Meal meal) {
    return data.accounts().phone() + "/" + meal.name();
  }
}
