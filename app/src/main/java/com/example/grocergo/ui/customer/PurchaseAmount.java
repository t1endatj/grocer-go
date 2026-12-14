package com.example.grocergo.ui.customer;

import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.example.grocergo.model.MarketData.Product;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.math.BigDecimal;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import static com.example.grocergo.util.Formatters.weight;

// dùng chung ô nhập khối lượng và bộ đếm số lượng cho các màn mua hàng
public final class PurchaseAmount {
    private static final String[] LABELS={"200 g","300 g","500 g","1 kg"};
    private static final int[] WEIGHTS={200,300,500,1000};

    private PurchaseAmount() {}

    public static void bind(MarketViews ui,LinearLayout target,Product product,int amount,IntSupplier limit,IntConsumer change) {
        if(!product.byWeight()) {
            ui.quantity(target,product,amount,limit.getAsInt(),change);
            return;
        }
        View row=ui.inflate(R.layout.view_purchase_weight,target);
        ui.append(target,row,8);
        EditText entry=MarketViews.get(row,R.id.purchase_weight);
        Button unit=MarketViews.get(row,R.id.purchase_unit);
        boolean[] kilos={amount>=1000};
        showUnit(entry,unit,kilos[0],amount);
        ui.watch(entry,value -> {
            int grams=parse(value,kilos[0]);
            int max=limit.getAsInt();
            boolean valid=grams>=1 && grams<=max;
            boolean incomplete=value.isEmpty() || value.endsWith(",") || value.endsWith(".")
                || (kilos[0] && value.equals("0"));
            entry.setError(valid || incomplete?null:"Nhập từ 1 g đến "+weight(max));
            change.accept(valid?grams:0);
        });
        unit.setOnClickListener(v -> {
            int grams=parse(entry.getText().toString(),kilos[0]);
            kilos[0]=!kilos[0];
            showUnit(entry,unit,kilos[0],grams);
        });
        ui.choices(target,LABELS,-1,index -> {
            kilos[0]=WEIGHTS[index]>=1000;
            showUnit(entry,unit,kilos[0],WEIGHTS[index]);
        });
    }

    // đổi cách hiển thị g hoặc kg mà vẫn giữ nguyên khối lượng đã nhập
    private static void showUnit(EditText entry,Button unit,boolean kilos,int grams) {
        unit.setText(kilos?"kg ▾":"g ▾");
        unit.setContentDescription(kilos?"Đơn vị kilôgam. Đổi sang gam":"Đơn vị gam. Đổi sang kilôgam");
        entry.setHint(kilos?"Ví dụ 0,35":"Ví dụ 350");
        entry.setText(format(grams,kilos));
        entry.setSelection(entry.length());
    }

    static String format(int grams,boolean kilos) {
        if(grams<=0) return "";
        if(!kilos) return String.valueOf(grams);
        return BigDecimal.valueOf(grams,3).stripTrailingZeros().toPlainString().replace('.',',');
    }

    // quy đổi số nhập sang gram nguyên và chấp nhận cả dấu phẩy lẫn dấu chấm
    static int parse(String value,boolean kilos) {
        String text=value.trim().replace(',','.');
        if(!text.matches("([0-9]+|[0-9]*\\.[0-9]+)")) return 0;
        try {
            return new BigDecimal(text).movePointRight(kilos?3:0).intValueExact();
        } catch(NumberFormatException | ArithmeticException invalid) {
            return 0;
        }
    }
}
