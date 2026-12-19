package com.example.grocergo.ui.common;

import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.util.Formatters.money;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

// dựng các thành phần giao diện dùng chung từ bố cục và kiểu hiển thị của ứng dụng
public final class MarketViews {
  private static final int NOTE_LENGTH = 120;
  private final MainActivity activity;
  private final LayoutInflater inflater;
  private final LruCache<Integer, Bitmap> productImages = new LruCache<>(20);

  public MarketViews(MainActivity activity) {
    this.activity = activity;
    inflater = activity.getLayoutInflater();
  }

  public int dp(float value) {
    return (int) (value * activity.getResources().getDisplayMetrics().density + .5f);
  }

  public int color(int tint) {
    return activity.getColor(tint);
  }

  public View inflate(int layout, ViewGroup parent) {
    return inflater.inflate(layout, parent, false);
  }

  public static <T extends View> T get(View root, int id) {
    return root.findViewById(id);
  }

  public static void text(View root, int id, CharSequence value) {
    MarketViews.<TextView>get(root, id).setText(value);
  }

  public static void visible(View view, boolean on) {
    view.setVisibility(on ? View.VISIBLE : View.GONE);
  }

  // dùng ảnh thu nhỏ cho thẻ và dòng món, giữ ảnh gốc cho màn chi tiết
  public void productThumbnail(ImageView view, int resource) {
    Bitmap preview = productImages.get(resource);
    if (preview == null) {
      BitmapFactory.Options options = new BitmapFactory.Options();
      options.inSampleSize = 2;
      preview = BitmapFactory.decodeResource(activity.getResources(), resource, options);
      if (preview != null) productImages.put(resource, preview);
    }
    if (preview == null) view.setImageResource(resource);
    else view.setImageBitmap(preview);
  }

  public void append(LinearLayout parent, View child, int top) {
    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) child.getLayoutParams();
    if (p == null)
      p =
          new LinearLayout.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    p.topMargin = dp(top);
    parent.addView(child, p);
  }

  public LinearLayout row(LinearLayout parent, int gap) {
    LinearLayout result = (LinearLayout) inflate(R.layout.view_row, parent);
    append(parent, result, gap);
    return result;
  }

  public LinearLayout card(LinearLayout parent) {
    LinearLayout card = (LinearLayout) inflate(R.layout.view_card, parent);
    append(parent, card, parent.getChildCount() == 0 ? 0 : 9);
    return card;
  }

  public void title(LinearLayout target, String text) {
    addText(target, R.layout.view_title, text, target.getChildCount() == 0 ? 0 : 8);
  }

  public TextView body(LinearLayout target, String text) {
    return addText(target, R.layout.view_body, text, target.getChildCount() == 0 ? 0 : 5);
  }

  public TextView note(LinearLayout target, String text) {
    return addText(target, R.layout.view_note, text, target.getChildCount() == 0 ? 0 : 5);
  }

  private TextView addText(LinearLayout target, int layout, String value, int gap) {
    TextView view = (TextView) inflate(layout, target);
    view.setText(value);
    append(target, view, gap);
    return view;
  }

  public void heading(LinearLayout target, String label, String action, Runnable callback) {
    View item = inflate(R.layout.view_heading, target);
    text(item, R.id.label, label);
    TextView click = get(item, R.id.action);
    visible(click, callback != null || !action.isEmpty());
    click.setText(action);
    click.setFocusable(callback != null);
    if (callback != null) click.setOnClickListener(v -> callback.run());
    append(target, item, 3);
  }

  public void hero(LinearLayout target, String kicker, String label, String note, int image) {
    View hero = inflate(R.layout.view_hero, target);
    text(hero, R.id.eyebrow, kicker);
    visible(get(hero, R.id.eyebrow), !kicker.isEmpty());
    text(hero, R.id.label, label);
    text(hero, R.id.note, note);
    ImageView photo = get(hero, R.id.photo);
    visible(photo, image != 0);
    if (image != 0) photo.setImageResource(image);
    append(target, hero, target.getChildCount() == 0 ? 0 : 9);
  }

  public void link(
      LinearLayout target, String label, String description, int icon, Runnable callback) {
    append(
        target,
        linkView(target, label, description, icon, callback),
        target.getChildCount() == 0 ? 0 : 8);
  }

  public void listLink(
      LinearLayout target, String label, String description, int icon, Runnable callback) {
    View link = linkView(target, label, description, icon, callback);
    link.setBackgroundColor(Color.TRANSPARENT);
    listRow(target, link);
  }

  public void listRow(LinearLayout target, View row) {
    if (target.getChildCount() > 0) target.addView(inflate(R.layout.view_divider, target));
    target.addView(row);
  }

  private View linkView(
      LinearLayout target, String label, String description, int icon, Runnable callback) {
    View link = inflate(R.layout.view_link, target);
    text(link, R.id.label, label);
    text(link, R.id.note, description);
    MarketViews.<ImageView>get(link, R.id.glyph).setImageResource(icon);
    link.setOnClickListener(view -> callback.run());
    return link;
  }

  public TextView price(LinearLayout target, String label, int value, boolean total) {
    View row = inflate(R.layout.view_line, target);
    text(row, R.id.label, label);
    TextView amount = get(row, R.id.amount);
    amount.setText(money(value));
    if (total) {
      amount.setTextSize(21);
      amount.setTextColor(color(R.color.forest));
      MarketViews.<TextView>get(row, R.id.label).setTypeface(null, Typeface.BOLD);
    }
    append(target, row, target.getChildCount() == 0 ? 0 : 6);
    return amount;
  }

  public void divider(LinearLayout target) {
    append(target, inflate(R.layout.view_divider, target), 8);
  }

  public void food(LinearLayout target, Line line) {
    food(target, line, true);
  }

  public void food(LinearLayout target, Line line, boolean showNote) {
    food(target, line, 0, line.price(), showNote);
  }

  public void orderFood(LinearLayout target, Order order, int index, boolean weighed) {
    Line line = order.line(index);
    int grams = weighed ? order.weighedGrams(index) : 0;
    food(target, line, grams, grams > 0 ? order.actual(index) : line.price(), true);
  }

  private void food(LinearLayout target, Line line, int actual, int amount, boolean showNote) {
    View row = inflate(R.layout.view_food, target);
    productThumbnail(get(row, R.id.photo), line.product().image);
    text(row, R.id.label, line.product().name);
    text(row, R.id.note, line.describe(actual));
    text(row, R.id.amount, money(amount));
    append(target, row, 5);
    if (showNote && !line.preparationNote().isEmpty())
      note(target, "Ghi chú: " + line.preparationNote());
  }

  public Button button(LinearLayout target, String label, Runnable action) {
    return button(target, label, action, false);
  }

  public Button button(LinearLayout target, String label, Runnable action, boolean secondary) {
    Button button = addButton(target, label, secondary);
    button.setOnClickListener(view -> action.run());
    return button;
  }

  private Button addButton(LinearLayout target, String label, boolean secondary) {
    Button button =
        (Button) inflate(secondary ? R.layout.view_secondary : R.layout.view_button, target);
    button.setText(label);
    append(target, button, 8);
    return button;
  }

  // Shared account header keeps the photo and action aligned at every font size.
  public void avatarHeader(LinearLayout target, String source, Runnable change) {
    LinearLayout row = row(target, 12);
    row.setGravity(Gravity.CENTER_VERTICAL);
    ImageView avatar = new ImageView(target.getContext());
    avatar.setImageResource(R.drawable.ic_user);
    avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
    android.graphics.drawable.GradientDrawable circle =
        new android.graphics.drawable.GradientDrawable();
    circle.setColor(0xffe8f2eb);
    circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
    avatar.setBackground(circle);
    avatar.setClipToOutline(true);
    avatar.setContentDescription("Ảnh đại diện");
    row.addView(avatar, new LinearLayout.LayoutParams(dp(76), dp(76)));
    OrderPhotos.bindThumbnail(avatar, source);
    LinearLayout actions = new LinearLayout(target.getContext());
    actions.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    lp.setMarginStart(dp(16));
    row.addView(actions, lp);
    body(actions, "Ảnh đại diện");
    Button button = button(actions, "Đổi ảnh", change, true);
    button.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(48)));
  }

  public void actionTile(
      LinearLayout row, String label, String description, int icon, Runnable action) {
    LinearLayout card = card(row);
    LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -2, 1);
    slot.setMargins(dp(4), dp(4), dp(4), dp(4));
    card.setLayoutParams(slot);
    card.setMinimumHeight(dp(128));
    ImageView image = new ImageView(row.getContext());
    image.setImageResource(icon);
    image.setColorFilter(color(R.color.forest));
    card.addView(image, new LinearLayout.LayoutParams(dp(28), dp(28)));
    body(card, label).setTypeface(null, Typeface.BOLD);
    note(card, description);
    card.setFocusable(true);
    card.setClickable(true);
    card.setContentDescription(label + ". " + description);
    card.setOnClickListener(v -> action.run());
  }

  public void logoutAction(LinearLayout target, String label, Runnable logout) {
    boolean hadChildren = target.getChildCount() > 0;
    Button button =
        button(
            target,
            label,
            () ->
                new android.app.AlertDialog.Builder(target.getContext())
                    .setTitle("Đăng xuất?")
                    .setMessage("Bạn có thể đăng nhập lại để tiếp tục công việc.")
                    .setNegativeButton("Ở lại", null)
                    .setPositiveButton("Đăng xuất", (d, w) -> logout.run())
                    .show());
    if (!hadChildren && button.getLayoutParams() instanceof LinearLayout.LayoutParams) {
      ((LinearLayout.LayoutParams) button.getLayoutParams()).topMargin = 0;
    }
    button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffb3261e));
    button.setTextColor(Color.WHITE);
    button.setMinHeight(dp(46));
  }

  public void sourceLink(LinearLayout target, String label, String url) {
    if (url == null || !url.startsWith("https://")) return;
    smallAction(
        target,
        label,
        () -> {
          try {
            target
                .getContext()
                .startActivity(
                    new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
          } catch (android.content.ActivityNotFoundException error) {
            android.widget.Toast.makeText(
                    target.getContext(), url, android.widget.Toast.LENGTH_LONG)
                .show();
          }
        });
  }

  public void smallAction(LinearLayout row, String label, Runnable action) {
    TextView link = (TextView) inflate(R.layout.view_text_button, row);
    link.setText(label);
    link.setOnClickListener(view -> action.run());
    row.addView(link);
  }

  public IntSupplier choiceButton(
      LinearLayout target, String title, String[] choices, int initial) {
    int[] selected = {initial};
    Button button = addButton(target, choices[initial] + " ▾", true);
    button.setOnClickListener(
        view ->
            pick(
                title,
                choices,
                selected[0],
                index -> {
                  selected[0] = index;
                  button.setText(choices[index] + " ▾");
                }));
    return () -> selected[0];
  }

  public void toggleButton(
      LinearLayout target,
      boolean selected,
      String onLabel,
      String offLabel,
      Consumer<Boolean> onChange) {
    Button button = addButton(target, selected ? onLabel : offLabel, true);
    button.setSelected(selected);
    button.setOnClickListener(
        view -> {
          boolean next = !button.isSelected();
          button.setSelected(next);
          button.setText(next ? onLabel : offLabel);
          onChange.accept(next);
        });
  }

  public void badge(LinearLayout target, String label) {
    TextView badge = (TextView) inflate(R.layout.view_chip, target);
    badge.setText(label);
    badge.setTextColor(color(R.color.forest));
    badge.setMinHeight(dp(28));
    badge.setPadding(dp(10), dp(5), dp(10), dp(5));
    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    params.topMargin = dp(5);
    target.addView(badge, params);
  }

  public void choices(LinearLayout target, String[] options, int selected, IntConsumer choose) {
    LinearLayout row = row(target, 5);
    for (int i = 0; i < options.length; i++) {
      final int index = i;
      TextView chip = (TextView) inflate(R.layout.view_chip, row);
      chip.setText(options[i]);
      chip.setTextSize(12);
      chip.setMinHeight(dp(48));
      chip.setPadding(dp(4), dp(2), dp(4), dp(2));
      chip.setSelected(i == selected);
      if (i == selected) {
        chip.setTextColor(Color.WHITE);
        chip.setBackgroundResource(R.drawable.bg_forest_pill);
      }
      LinearLayout.LayoutParams params =
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      if (i > 0) params.leftMargin = dp(5);
      row.addView(chip, params);
      chip.setOnClickListener(view -> choose.accept(index));
    }
  }

  public ImageButton icon(ViewGroup target, int icon, String description, Runnable action) {
    ImageButton button = (ImageButton) inflate(R.layout.view_round, target);
    button.setImageResource(icon);
    button.setContentDescription(description);
    if (action != null) button.setOnClickListener(view -> action.run());
    return button;
  }

  public void header(FrameLayout target, int icon, String description, Runnable action) {
    ImageButton button = icon(target, icon, description, action);
    FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER);
    target.addView(button, layout);
  }

  public void tint(ImageView image, int tint) {
    image.setImageTintList(ColorStateList.valueOf(tint));
  }

  public static final class Field {
    public final EditText entry;
    private final TextView note;

    Field(EditText entry, TextView note) {
      this.entry = entry;
      this.note = note;
    }

    public String value() {
      return entry.getText().toString().trim();
    }

    public void helper(String message, boolean error, int color) {
      note.setText(message);
      note.setTextColor(error ? 0xff9b2b20 : color);
      visible(note, !message.isEmpty());
    }
  }

  public Field field(
      LinearLayout target, String label, String value, int input, int max, boolean multiline) {
    View view = inflate(R.layout.view_field, target);
    text(view, R.id.label, label);
    EditText entry = get(view, R.id.entry);
    entry.setInputType(input);
    if (multiline) {
      entry.setMinLines(2);
      entry.setGravity(Gravity.TOP | Gravity.START);
    } else entry.setSingleLine(true);
    entry.setFilters(new InputFilter[] {new InputFilter.LengthFilter(max)});
    entry.setText(value);
    entry.setContentDescription(label);
    entry.setSaveEnabled(false);
    append(target, view, 8);
    return new Field(entry, get(view, R.id.note));
  }

  public void watch(EditText entry, Consumer<String> action) {
    entry.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence text, int start, int before, int count) {
            action.accept(text.toString());
          }

          @Override
          public void afterTextChanged(Editable editable) {}
        });
  }

  public void pick(String title, String[] choices, int selected, IntConsumer selection) {
    new AlertDialog.Builder(activity)
        .setTitle(title)
        .setSingleChoiceItems(
            choices,
            selected,
            (dialog, index) -> {
              dialog.dismiss();
              selection.accept(index);
            })
        .setNegativeButton("Hủy", null)
        .show();
  }

  public Dialog showBottomSheet(View content, String title) {
    Dialog dialog = new Dialog(activity);
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    dialog.setContentView(content);
    dialog.setTitle(title);
    Window window = dialog.getWindow();
    window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    window.setGravity(Gravity.BOTTOM);
    dialog.show();
    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    return dialog;
  }

  public void emptyState(
      LinearLayout target, int image, String title, String note, String action, Runnable onClick) {
    View state = inflate(R.layout.view_empty_state, target);
    MarketViews.<ImageView>get(state, R.id.photo).setImageResource(image);
    text(state, R.id.label, title);
    text(state, R.id.note, note);
    text(state, R.id.action, action);
    get(state, R.id.action).setOnClickListener(v -> onClick.run());
    target.addView(state);
  }

  public EditText lineNoteField(LinearLayout target, String value) {
    EditText entry =
        field(
                target,
                "Ghi chú cho món (tùy chọn)",
                value,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                NOTE_LENGTH,
                false)
            .entry;
    entry.setHint("Ví dụ: đánh vảy cá, thái mỏng…");
    return entry;
  }

  public void profileForm(
      LinearLayout target,
      String[] names,
      String[] values,
      double score,
      Consumer<String[]> onSave) {
    LinearLayout card = card(target);
    note(
        card,
        score > 0
            ? String.format(Locale.forLanguageTag("vi-VN"), "Điểm đánh giá · %.1f/5 sao", score)
            : "Chưa có đánh giá");
    Field[] fields = new Field[values.length];
    for (int i = 0; i < fields.length; i++)
      fields[i] = field(card, names[i], values[i], InputType.TYPE_CLASS_TEXT, 50, false);
    Button save =
        button(
            card,
            "Lưu hồ sơ",
            () -> {
              for (int i = 0; i < fields.length; i++) values[i] = fields[i].value();
              onSave.accept(values);
            });
    Runnable validate =
        () -> {
          boolean valid = true;
          for (Field field : fields) valid &= !field.value().isEmpty();
          save.setEnabled(valid);
        };
    for (Field field : fields) watch(field.entry, v -> validate.run());
    validate.run();
  }

  // giữ trạng thái nút tăng giảm số lượng ngay trong dòng đang chỉnh
  public void quantity(
      LinearLayout target, Product product, int initial, int max, IntConsumer changed) {
    LinearLayout row = row(target, 4);
    row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    ImageButton less = icon(row, R.drawable.ic_less, "Giảm số lượng", null);
    row.addView(less, new LinearLayout.LayoutParams(dp(48), dp(48)));
    TextView value = (TextView) inflate(R.layout.view_text_button, row);
    row.addView(value);
    ImageButton plus = icon(row, R.drawable.ic_add, "Tăng số lượng", null);
    row.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
    int[] amount = {initial};
    IntConsumer step =
        delta -> {
          amount[0] += delta;
          value.setText(product.amountLabel(amount[0]));
          less.setEnabled(amount[0] > 1);
          less.setAlpha(less.isEnabled() ? 1f : .45f);
          plus.setEnabled(amount[0] < max);
          plus.setAlpha(plus.isEnabled() ? 1f : .45f);
          if (delta != 0) changed.accept(amount[0]);
        };
    less.setOnClickListener(view -> step.accept(-1));
    plus.setOnClickListener(view -> step.accept(1));
    step.accept(0);
  }
}
