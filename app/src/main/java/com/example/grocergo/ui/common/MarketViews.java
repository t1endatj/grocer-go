package com.example.grocergo.ui.common;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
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
import com.example.grocergo.model.MarketData.Line;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import static com.example.grocergo.util.Formatters.money;

public final class MarketViews {
    public final MainActivity activity;
    private final LayoutInflater inflater;

    public MarketViews(MainActivity activity) { this.activity = activity; inflater = activity.getLayoutInflater(); }
    public int dp(float value) { return (int) (value * activity.getResources().getDisplayMetrics().density + .5f); }
    public int color(int tint) { return activity.getColor(tint); }
    public View inflate(int layout, ViewGroup parent) { return inflater.inflate(layout, parent, false); }
    public static <T extends View> T get(View root, int id) { return root.findViewById(id); }
    public static void text(View root, int id, CharSequence value) { MarketViews.<TextView>get(root, id).setText(value); }
    public static void visible(View view, boolean on) { view.setVisibility(on ? View.VISIBLE : View.GONE); }

    public void append(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) child.getLayoutParams();
        if (p == null) p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        parent.addView(child, p);
    }

    public LinearLayout stack(LinearLayout parent, int gap) {
        LinearLayout result = (LinearLayout) inflate(R.layout.view_stack, parent);
        append(parent, result, gap);
        return result;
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
    public void title(LinearLayout target, String text) { addText(target, R.layout.view_title, text, target.getChildCount() == 0 ? 0 : 8); }
    public TextView body(LinearLayout target, String text) { return addText(target, R.layout.view_body, text, target.getChildCount() == 0 ? 0 : 5); }
    public void note(LinearLayout target, String text) { addText(target, R.layout.view_note, text, target.getChildCount() == 0 ? 0 : 5); }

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
        visible(click, callback != null);
        if (callback != null) { click.setText(action); click.setOnClickListener(v -> callback.run()); }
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
    public void link(LinearLayout target, String label, String description, int icon, Runnable callback) {
        append(target, linkView(target, label, description, icon, callback), target.getChildCount() == 0 ? 0 : 8);
    }
    public void listLink(LinearLayout target, String label, String description, int icon, Runnable callback) {
        View link = linkView(target, label, description, icon, callback);
        link.setBackgroundColor(Color.TRANSPARENT);
        listRow(target, link);
    }
    public void listRow(LinearLayout target, View row) {
        if (target.getChildCount() > 0) target.addView(inflate(R.layout.view_divider, target));
        target.addView(row);
    }
    private View linkView(LinearLayout target, String label, String description, int icon, Runnable callback) {
        View link = inflate(R.layout.view_link, target);
        text(link, R.id.label, label);
        text(link, R.id.note, description);
        MarketViews.<ImageView>get(link, R.id.glyph).setImageResource(icon);
        link.setOnClickListener(view -> callback.run());
        return link;
    }
    public void line(LinearLayout target, String label, String value, boolean total) {
        View row = inflate(R.layout.view_line, target);
        text(row, R.id.label, label);
        TextView amount = get(row, R.id.amount);
        amount.setText(value);
        if (total) {
            amount.setTextSize(21);
            amount.setTextColor(color(R.color.forest));
            MarketViews.<TextView>get(row, R.id.label).setTypeface(null, Typeface.BOLD);
        }
        append(target, row, target.getChildCount() == 0 ? 0 : 6);
    }
    public void price(LinearLayout target, String label, int value, boolean total) { line(target, label, money(value), total); }
    public void divider(LinearLayout target) { append(target, inflate(R.layout.view_divider, target), 8); }

    public void food(LinearLayout target, Line line, int actual) {
        View row = inflate(R.layout.view_food, target);
        MarketViews.<ImageView>get(row, R.id.photo).setImageResource(line.product().image);
        text(row, R.id.label, line.product().name);
        text(row, R.id.note, line.describe(actual));
        text(row, R.id.amount, money(actual > 0 ? line.priceAt(actual) : line.price()));
        append(target, row, 5);
    }
    public Button button(LinearLayout target, String label, Runnable action) { return button(target, label, action, false); }
    public Button button(LinearLayout target, String label, Runnable action, boolean secondary) {
        Button button = addButton(target, label, secondary);
        button.setOnClickListener(view -> action.run());
        return button;
    }
    private Button addButton(LinearLayout target, String label, boolean secondary) {
        Button button = (Button) inflate(secondary ? R.layout.view_secondary : R.layout.view_button, target);
        button.setText(label);
        append(target, button, 8);
        return button;
    }
    public void smallAction(LinearLayout row, String label, Runnable action) {
        TextView link = (TextView) inflate(R.layout.view_text_button, row);
        link.setText(label);
        link.setOnClickListener(view -> action.run());
        row.addView(link);
    }
    public IntSupplier choiceButton(LinearLayout target, String title, String[] choices) {
        int[] selected = {0};
        Button button = addButton(target, choices[0] + " ▾", true);
        button.setOnClickListener(view -> pick(title, choices, selected[0], index -> {
            selected[0] = index;
            button.setText(choices[index] + " ▾");
        }));
        return () -> selected[0];
    }
    public void photoButton(LinearLayout target, String label, boolean attached, Consumer<Boolean> onChange) {
        toggleButton(target, attached, "Bỏ " + label, "Đính kèm " + label, onChange);
    }
    public void toggleButton(LinearLayout target, boolean selected, String onLabel, String offLabel, Consumer<Boolean> onChange) {
        Button button = addButton(target, selected ? onLabel : offLabel, true);
        button.setSelected(selected);
        button.setOnClickListener(view -> {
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
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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
            chip.setPadding(dp(4), dp(2), dp(4), dp(2));
            chip.setSelected(i == selected);
            if (i == selected) {
                chip.setTextColor(Color.WHITE);
                chip.setBackgroundResource(R.drawable.bg_forest_pill);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) params.leftMargin = dp(5);
            row.addView(chip, params);
            chip.setOnClickListener(view -> choose.accept(index));
        }
    }

    public ImageButton icon(ViewGroup target, int icon, String description, Runnable action) {
        ImageButton button = (ImageButton) inflate(R.layout.view_round, target);
        button.setImageResource(icon);
        button.setContentDescription(description);
        button.setOnClickListener(view -> action.run());
        return button;
    }
    public ImageButton header(FrameLayout target, int icon, String description, Runnable action) {
        ImageButton button = icon(target, icon, description, action);
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER);
        target.addView(button, layout);
        return button;
    }
    public void tint(ImageView image, int tint) { image.setImageTintList(ColorStateList.valueOf(tint)); }

    public static final class Field {
        public final EditText entry;
        private final TextView note;
        public Field(EditText entry, TextView note) { this.entry = entry; this.note = note; }
        public String value() { return entry.getText().toString().trim(); }
        public void helper(String message, boolean error, int color) {
            note.setText(message);
            note.setTextColor(error ? 0xff9b2b20 : color);
            visible(note, !message.isEmpty());
        }
    }
    public Field field(LinearLayout target, String label, String value, int input, int max, boolean multiline) {
        View view = inflate(R.layout.view_field, target);
        text(view, R.id.label, label);
        EditText entry = get(view, R.id.entry);
        entry.setInputType(input);
        if (multiline) { entry.setMinLines(2); entry.setGravity(Gravity.TOP | Gravity.START); }
        else entry.setSingleLine(true);
        entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        entry.setText(value);
        entry.setContentDescription(label);
        entry.setSaveEnabled(false);
        append(target, view, 8);
        return new Field(entry, get(view, R.id.note));
    }
    public void watch(EditText entry, Consumer<String> action) {
        entry.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { action.accept(text.toString()); }
            @Override public void afterTextChanged(Editable editable) {}
        });
    }
    public void pick(String title, String[] choices, int selected, IntConsumer selection) {
        new AlertDialog.Builder(activity).setTitle(title).setSingleChoiceItems(choices, selected, (dialog, index) -> {
            dialog.dismiss();
            selection.accept(index);
        }).setNegativeButton("Hủy", null).show();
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
    public void colorPlate(View view, int fill, int border, float corners) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(corners));
        if (border != 0) shape.setStroke(dp(1), border);
        view.setBackground(shape);
    }
}
